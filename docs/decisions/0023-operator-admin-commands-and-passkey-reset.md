---
status: accepted
date: 2026-12-10
---

# 첫 소유자와 패스키 초기화는 API 이미지의 일회용 관리 명령으로, 복구 알림은 운영 알림 주소로

## 맥락과 문제

FR-AUTH-05는 첫 소유자 계정을 저장소에 개인 식별 값을 남기지 않고 만들고, 같은 방법으로 소유자의 패스키를 초기화하라고 했다. POL-AUTH-06은 패스키를 모두 잃은 운영자를 다른 소유자가 본인 확인 뒤 복구하고(②), 복구하면 당사자와 모든 소유자에게 메일로 알리며 활동 기록에 남기고(③), 소유자가 모두 로그인하지 못하면 일회용 관리 명령으로 초기화한다(④)고 정했다. 개발 1단계 M4 PR C3에서 명령을 어디에 두고 어떻게 실행할지, 알림을 어디로 보낼지 정해야 했다. 기준은 Spring Boot 참조 문서("Application Exit", `spring.main.web-application-type=none`), Cloud Run Jobs 문서, NIST SP 800-63B-4 4.2(복구 알림)다.

## 결정

- 명령은 비어 있는 `jobs` 모듈이 아니라 **API 이미지 안**에 둔다(`operation.command`). 매퍼·DB 설정·활동 기록을 그대로 다시 쓰고, 같은 이미지라 스키마와 어긋날 일이 없다. Cloud Run Job이 API 이미지를 `SPRING_MAIN_WEBAPPLICATIONTYPE=none`, `MATFOLLOW_COMMAND_NAME=<명령>`으로 실행한다. `ApplicationRunner`가 명령을 한 번 돌리고 `main`이 `SpringApplication.exit`로 끝낸다. 실패하면 시작이 멈추고 0이 아닌 코드로 끝나 Job이 실패로 남는다.
- `bootstrap-owner`: `MATFOLLOW_COMMAND_PROVIDER`·`SUBJECT`·`NICKNAME`으로 회원·소셜 계정·소유자 지정을 한 트랜잭션에서 만든다. 활성 소유자가 이미 있으면 아무것도 바꾸지 않고 실패한다(소유자 역할 행을 잠그고 센다). 공급자의 사용자 번호는 로그에 남기지 않고 공개 회원 번호만 남긴다. 활동 기록은 새 소유자 이름으로 `bootstrap_owner`, `detail.via = command`.
- `reset-passkeys`: `MATFOLLOW_COMMAND_PUBLICID`·`REASON`으로 그 운영자의 패스키를 모두 지우고 세션을 끊는다. 활동 기록 `passkey_reset`의 `admin_id`는 대상 자신, 접속지는 `0.0.0.0`(네트워크 요청 아님), `detail.via = command`.
- 관리자 화면 복구는 `POST /api/v1/admin/admins/{id}:resetPasskeys`(`admin.manage`, `If-Match`, 본인 확인 사유 필수)다. 자기 패스키는 여기서 지울 수 없다(422). 지운 뒤 운영자는 다음 로그인 때 1단계 세션으로 새 패스키를 등록한다(첫 패스키 예외, [0020](0020-passkey-second-factor.md)).
- 복구 알림은 운영 설정 `operator_alert_emails`의 모든 주소에 `passkey_reset` 메일로 같은 트랜잭션에서 발송함(`mail_outbox`)에 넣는다. 소셜 로그인이 openid scope만 써서 운영자 개인 이메일이 없기 때문이다. 업무 주소를 소유자들이 함께 보면 "당사자와 모든 소유자에게 알림"을 채운다. 받는 주소가 없으면 복구하지 않는다(알림은 복구의 필수 요건).

## 검토한 다른 안

- **`jobs` 모듈에 따로 만들기**: 매퍼와 DB 설정을 복사해야 하고 두 곳이 어긋날 수 있다. 정기 작업이 생기면 그때 `jobs`를 쓴다.
- **마이그레이션으로 첫 소유자 넣기**: 개인 식별 값이 저장소에 남는다(FR-AUTH-05 위반).
- **운영자마다 연락 메일 받기**: 개인정보 항목이 늘고 처리방침을 고쳐야 한다. 지금은 업무 주소로 충분하다.

## 결과

- 좋은 점: 새 의존성과 새 이미지 없이 Cloud Run Job 하나로 된다. 복구가 모두 활동 기록과 알림을 남긴다.
- 나쁜 점: API 이미지가 명령 코드도 담는다. 명령은 환경 변수가 있을 때만 돈다. 알림이 개인 주소가 아닌 업무 주소로 가므로 당사자가 그 주소를 보지 않으면 직접 알려야 한다.

## 확인 방법

- `OperatorCommandsTests`: 첫 소유자 만들기와 기록, 소유자가 있으면 실패, 틀린 입력, 명령으로 패스키 초기화와 알림, 없는 운영자.
- `PasskeyResetTests`: 소유자가 다른 운영자 초기화(패스키 0개, 세션 끊김, 기록, 알림 메일, 재등록), 알림 주소 없음 422, 자기 자신 422, 사유 없음 400, `If-Match` 없음 428.
- `AdminPermissionMatrixTests`: 새 운영 API 한 줄.
