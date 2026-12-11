---
status: accepted
date: 2026-12-11
---

# 제보·문의, 메일 발송, 행동 로그: 한 트랜잭션의 아웃박스와 서명 토큰, 허용 목록

## 맥락과 문제

로그인 없이 제보·문의와 개인정보 요청을 받고(FR-INQ-01~06, 설계 문서 F-11·F-12), 결과를 메일로 알리며(F-13), 성공 지표를 재는 행동 로그를 모은다(FR-EVT-01~06, F-18). 메일 서비스(Amazon SES)가 멈춰도 접수는 성공해야 하고, IP·위치·이메일 같은 값은 남기지 않아야 한다. 운영 계정(SES 도메인 인증, 프로덕션 접근)은 아직 없다.

## 고려한 선택지

- 메일 보내기: 요청 안에서 바로 SES 호출 / 트랜잭션 아웃박스(`mail_outbox`) + 예약 작업
- SES 클라이언트: Spring Mail(SMTP, 비밀번호 필요) / AWS SDK v2 `sesv2`(IAM 역할, 키 없음)
- SDK HTTP 클라이언트: 기본(Apache·Netty 둘 다) / `url-connection-client` 하나
- 본인 확인 토큰: DB에 무작위 토큰 저장 / 서버가 서명한 토큰(문의 번호 + 만료, HMAC-SHA256)
- 행동 로그 받기: JSON만 / `text/plain`의 JSON도(sendBeacon)
- IP별 요청 제한: 새 필터 / 로그인 제한 필터를 일반화해 하나 더

## 결정

- **아웃박스.** 접수·회신·알림은 업무 변경과 같은 트랜잭션에서 `mail_outbox`에 넣기만 하고(`MailQueue`), `MailDispatcher`가 5분마다 `for update skip locked`로 50통씩 가져와 보낸다. 실패하면 `2^시도`분 뒤(최대 6시간) 다시 하고 10번이면 `failed`, 운영자가 `:retry`로 되살린다. 보낸 행은 5일 뒤 지운다(POL-PRIV-04. 설계 문서의 7일을 정책서 값에 맞춤). 트랜잭션 아웃박스는 업무 변경과 메시지 요청의 원자성을 지키는 표준 패턴이다([microservices.io Transactional outbox](https://microservices.io/patterns/data/transactional-outbox.html)).
- **SES.** AWS SDK v2 `sesv2`의 `SendEmail`을 서버 IAM 역할로 부른다([SES API v2 SendEmail](https://docs.aws.amazon.com/ses/latest/APIReference-V2/API_SendEmail.html), [SDK 자격 증명 기본 공급자 체인](https://docs.aws.amazon.com/sdk-for-java/latest/developer-guide/credentials-chain.html)). HTTP 클라이언트는 JDK 내장 연결을 쓰는 `url-connection-client` 하나만 두고 Apache·Netty를 뺀다(의존성 최소, 연결 2초·응답 5초). 버전은 AWS BOM으로 맞춘다. 로컬·시험은 `provider=log`로 보내지 않고 제목만 로그에 남긴다(받는 주소·본문은 남기지 않음, NFR-PRIV-02). 메일은 일반 글자라 자리표시자에 HTML 이스케이프가 필요 없다.
- **본인 확인 토큰.** `문의번호.만료초.HMAC-SHA256(Base64URL)`을 서명해 메일 링크(`/contact/verify?token=`)에 넣고 DB에 두지 않는다(F-12). 비교는 `MessageDigest.isEqual`(상수 시간). 키는 운영에서 `MATFOLLOW_INQUIRY_TOKEN_KEY`(Parameter Store)로만 넣고, 없으면 앱이 시작하지 않는다. 로컬은 비우면 임시 키를 만든다. 화면은 링크를 연 것만으로 확인하지 않고 버튼을 눌러야 확인한다(메일 보안 검사기의 미리 열기 대비).
- **접수 규칙(F-11).** 출처 확인 → IP별 1분 한도(기본 30, 서버 메모리, IP 저장 안 함) → 서비스 전체 한 시간 한도(기본 60, DB에서 셈) → 허니팟·최소 작성 시간 3초(저장하지 않고 같은 202) → 검증 → 스팸 단어(`app.search_key`로 정규화해 포함 비교)는 `rejected`·메모 "스팸 단어"로 남기고 메일 없음. 회신 이메일은 동의(`replyConsent`)가 있어야 받고 `consented_at`을 남긴다(FR-INQ-02, 개인정보 보호법 제15조). 응답은 202와 목표 처리 기한(`dueOn`, FR-INQ-04). 한도 값은 운영 설정 표 대신 앱 설정(`matfollow.inquiry.hourly-limit`)에 둔다(키를 하나 더 만들 만큼 자주 바꾸지 않음).
- **운영 처리(API 명세서 9.5).** 상태·메모는 `If-Match`와 JSON Merge Patch. 완료·반려하면 `closed_at`과 회신 이메일 파기일(+5일)을 넣고, 다시 열면 지운다. 개인정보 요청은 본인 확인 전 완료 불가(422 `PRIVACY_NOT_VERIFIED`), 삭제 요청을 완료하면 그 주소의 회신 이메일과 보내지 않은 메일(처리 결과 회신은 남김)을 지운다. 원문 보기·내보내기는 사유와 함께 활동 기록(`view`·`export`)에 남긴다. 영상 제보는 `:to-intake`로 대기열에 넣고(콘텐츠 모듈이 연 `IntakeSubmissions` 창구) 문의 번호를 남긴다.
- **행동 로그(F-18).** `POST /v1/events`는 `application/json`과 `text/plain`을 받고(본문 16KB), 종류별로 정한 `props` 키만 남긴다. 글자 100자·숫자·참거짓만 받고 객체·배열은 버린다. 검색어의 7자리 이상 숫자는 가린다. 시각이 하루보다 오래됐거나 5분보다 앞선 줄은 버린다. 화면은 기기 저장소의 무작위 익명 ID로 10건마다 또는 페이지를 떠날 때 `navigator.sendBeacon`으로 보낸다(`text/plain`은 CORS 사전 요청이 없는 형식, [Beacon API](https://developer.mozilla.org/docs/Web/API/Navigator/sendBeacon)). 화면 오류(`POST /v1/client-errors`)는 이메일·긴 숫자·질의 문자열을 지워 서버 로그에 남긴다.
- **요청 제한 필터.** 로그인 제한 필터를 `IpRateLimitFilter`로 일반화해 로그인 경로와 로그인 없는 쓰기에 따로 하나씩 둔다.

## 줄이거나 미룬 것

- **열람 내보내기**는 내보내기 버킷과 서명 URL 대신, 운영자가 받는 JSON(`:export`)으로 만든다. 버킷은 돈이 드는 외부 자원이고, Phase 1의 정보주체 자료(그 이메일의 문의 기록)는 작다. 운영자가 회신에 담아 보낸다.
- **가게 관계자 확인 기록**(`owner-verifications`)은 서비스 정책서 POL-INQ-05가 Phase 2(리뷰 삭제 요청)로 정해 만들지 않았다.
- **확인 메일 다시 받기**는 따로 만들지 않고, 만료·틀린 링크 화면에서 요청을 다시 보내게 한다.
- **스팸 단어 응답**은 화면 설계서의 422 대신 설계 문서 F-11대로 저장하고 202로 답한다(봇에게 거른 사실을 알리지 않음).
- **매일 요약 메일**(`daily_summary`)은 운영 대시보드(M13)와 함께 정한다.
- **Core Web Vitals**(`web_vitals`)는 허용 목록에만 두고 화면 수집은 붙이지 않았다(`web-vitals` 의존성을 더하는 일, 결정 필요 항목).

## 결과

- 좋은 점: SES가 멈춰도 접수가 성공하고, 메일 요청은 접수와 함께 남거나 함께 사라진다. 비밀 값은 서명 키 하나이고 SES 키는 없다.
- 나쁜 점: 메일은 최대 5분 늦게 나간다. 서버를 여러 대로 늘리면 IP별 한도는 대수만큼 커진다(서비스 전체 한도는 DB라 그대로).
- 확인: `InquiryApiTests`(접수·검증·봇·스팸·알림·개인정보 흐름·운영 처리·발송·재시도·행동 로그), `InquiryRulesTests`(영업일·달력 기한, 토큰 만료·위조, 검색어 가림), 권한 표·공개 API 목록 시험, E2E(제보 양식과 본인 확인 화면).
