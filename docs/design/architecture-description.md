# 아키텍처 설계서

| 항목 | 내용 |
| --- | --- |
| 문서 | 아키텍처 설계서(Software Architecture Description, SAD) |
| 따르는 표준 | ISO/IEC/IEEE 42010:2022(이해관계자·관심사, 관점과 뷰, 결정 근거) |
| 대상 | 맛팔로우 Phase 1(웹 공개, 운영자 로그인만)과 Phase 2로 넓힐 때의 경로 |
| 기준 | 설계 문서 "맛팔로우 처음부터 다시 만들기 설계"(2026-12-10), 결정 기록 [0001~0010](../decisions/README.md), `main`의 `bdbf26a` |
| 작성일 | 2026-12-10 |

> 오픈 전 배포는 [결정 0027](../decisions/0027-single-ec2-before-launch.md)(EC2 한 대 + Docker Compose)를 따른다. 7·10장의 배포·백업은 그 기준으로 고쳤고, 다른 장에 남은 ECS·RDS·ALB 언급은 키운 뒤의 목표 구성([0025](../decisions/0025-hosting-on-aws.md))이다. 실행 절차의 원본은 [배포 가이드](../ops/deployment-guide.md)다.

이 문서는 시스템이 어떤 부품으로 이루어지고 요청과 데이터가 어디로 흐르는지를 한곳에 모은다. ISO/IEC/IEEE 42010의 구성대로 이해관계자와 관심사를 먼저 적고(1장), 관심사마다 그것을 다루는 뷰(2~11장)를 둔다. 각 선택의 이유와 버린 대안은 결정 기록(MADR)이 원본이므로 여기서는 결론과 링크만 적는다(12장). 그림은 C4 모델([c4model.com](https://c4model.com/))의 시스템 맥락 → 컨테이너 → 컴포넌트 순서로 내려가며, GitHub가 그리는 Mermaid로 썼다.

함께 읽는 문서: [데이터베이스 설계서](database-design.md)(정보 뷰의 상세), [API 명세서](api-specification.md)(인터페이스 뷰의 상세), [상세 설계서](software-design-description.md)(모듈·기능 단위 설계).

## 0. 이해관계자, 관심사, 뷰

| 이해관계자 | 주요 관심사 |
| --- | --- |
| 방문자 | 영상 속 가게를 빨리 찾고 길찾기로 넘어감, 위치·개인정보가 서버로 가지 않음 |
| 운영자(2명, 비개발자 포함) | 근거 입력이 빠름(1편 2분 목표), 휴대폰으로 대기열 사용, 문의 처리 기준이 화면에 있음 |
| 소유자(개발자) | 1인 개발로 유지보수 가능, 장애 대응·되돌리기가 쉬움, 비용 예측 가능 |
| 미래 개발자 | 같은 규칙으로 바로 일함, 모듈 경계가 분명함, 문서와 코드가 어긋나지 않음 |
| 가게 관계자·권리자 | 정보 오류 정정과 노출 조치를 공개 기준대로 받음 |
| 규제·법령 | 개인정보보호법·안전성 확보조치 기준, 위치정보법, 정보통신망법, YouTube API 약관 |

| 관심사 | 다루는 뷰(장) |
| --- | --- |
| 범위와 외부 의존 | 맥락 뷰(2장) |
| 부품과 책임, 기술 선택 | 컨테이너 뷰(3장), 기술 스택(11장) |
| 요청·데이터 흐름, 성능 | 동작 뷰(4장) |
| 코드 구조와 유지보수 | 컴포넌트 뷰(5장) |
| 데이터 정확성 | 정보 뷰(6장) |
| 배포, 되돌리기, 환경 | 배포 뷰(7장) |
| 보안과 개인정보 | 보안 뷰(8장) |
| 확장, 비용 | 용량 뷰(9장) |
| 가용성, 복구, 관측 | 운영 뷰(10장) |
| 결정과 그 근거, 뷰 사이의 일관성 | 결정 근거와 대응(12장) |

## 1. 품질 목표와 설계 원칙

맛팔로우는 유튜버가 다녀간 맛집을 지도에서 찾고, 영상 → 가게 위치 → 길찾기·예약을 한 번에 잇는 서비스다. 시스템 설계는 아래 품질 목표를 우선순위대로 따른다.

| 순위 | 품질 목표 | 이 설계에서 지키는 방법 |
| --- | --- | --- |
| 1 | 검색 노출과 빠른 첫 화면 | 공개 페이지는 Nuxt가 서버에서 그리고, 응답은 CDN이 5분 캐시한다(`Cache-Control: public, s-maxage=300`) |
| 2 | 데이터 정확성 | 업무 규칙을 DB 제약·트리거로 지키고, 모든 제약을 운영과 같은 PostGIS 이미지로 시험한다 |
| 3 | 보안과 개인정보 최소화 | 기본 거부, 서버 세션, 사용자 위치를 서버로 보내지 않음, IP를 저장하지 않음, 운영자는 2단계 인증 필수 |
| 4 | 운영 부담 최소화 | 관리할 곳은 AWS·GitHub·Mailgun 셋. 서버를 직접 운영하지 않고 관리형 서비스(Fargate, RDS)를 쓰고, 인프라는 Terraform 코드로 남긴다 |
| 5 | 옮길 수 있음 | 플랫폼 전용 기능 대신 표준(HTTP 캐시, 일반 PostgreSQL, OpenAPI)을 쓴다 |

원칙:

- **업무 규칙은 한 곳(Spring)에** 둔다. 화면(Nuxt, Phase 2 앱)은 API만 부른다.
- **표준이 있으면 표준**을 따른다(오류 RFC 9457, 동시 수정 RFC 9110, 지도 RFC 7946, 시각 RFC 3339, 문서 OpenAPI 3.1). 표준이 없으면 Google API 설계 지침(AIP)을 따른다.
- **규칙은 사람이 아니라 도구가 막는다**: 형식·린트·타입·시험·비밀 값 검사·OpenAPI 비교를 CI가 막는다([0007](../decisions/0007-code-format-and-ci-gates.md)).
- **요청 밖에서 일하지 않는다**: 정기 작업은 일회성 ECS 작업과 pg_cron에 맡기고, 서버 메모리에 쌓았다가 나중에 처리하는 구조를 두지 않는다. 작업은 배포·확장 때 언제든 교체되므로 메모리에 쌓은 일은 사라질 수 있다(처음 Cloud Run 기준으로 정한 원칙이지만 Fargate에서도 그대로 맞다, [0025](../decisions/0025-hosting-on-aws.md)).

## 2. 맥락 뷰

```mermaid
flowchart TB
  visitor["방문자<br/>(로그인 없음)"]
  operator["운영자·소유자<br/>(소셜 로그인 + 패스키)"]
  developer["개발자"]
  subgraph mf["맛팔로우"]
    system["맛팔로우 웹·API"]
  end
  youtube["YouTube<br/>임베드·썸네일"]
  maps["카카오맵·네이버 지도·T맵<br/>길찾기 앱"]
  kakaoShare["카카오톡 공유"]
  idp["카카오·Google<br/>OAuth2/OIDC"]
  license["공공데이터포털<br/>인허가 데이터"]
  mailgun["Mailgun<br/>메일 발송"]
  github["GitHub<br/>코드·CI"]

  visitor -- "지도·가게·영상 페이지" --> system
  operator -- "근거 입력·문의 처리" --> system
  developer -- "PR" --> github
  github -- "배포" --> system
  system -- "영상 임베드" --> youtube
  visitor -- "길찾기·예약(외부 앱으로 넘김)" --> maps
  visitor -- "공유" --> kakaoShare
  system -- "운영자 로그인" --> idp
  system -- "매일 동기화" --> license
  system -- "문의 회신·운영 요약" --> mailgun
```

| 외부 시스템 | 주고받는 것 | 지키는 조건 |
| --- | --- | --- |
| YouTube | 화면이 공식 임베드 플레이어로 영상을 재생 | API 수치(조회수·구독자 수)를 저장·표시·정렬에 쓰지 않음(YouTube API 약관). 썸네일을 공유 이미지로 쓰지 않음 |
| 카카오맵·네이버 지도·T맵 | 화면이 외부 앱 링크로 넘김 | 경로 안내를 직접 만들지 않음. 카카오 Local API 결과(이름·주소·좌표)는 저장하지 않고 장소 ID와 링크만 저장 |
| 카카오·Google 로그인 | OAuth2 Authorization Code(서버가 처리) | 액세스 토큰과 이메일을 저장하지 않음. (공급자, 사용자 번호)만 저장 |
| 공공데이터포털 인허가 | 일반음식점·휴게음식점·제과점 전국 데이터(일간 갱신) | 이용허락범위 제한 없음. 좌표 EPSG:5174를 `ST_Transform`으로 WGS84로 바꿈 |
| Mailgun | 문의 회신, 개인정보 요청 확인, 운영자 요약 메일 | 발신 전용 하위 도메인(mg.matfollow.com)에 SPF·DKIM, matfollow.com에 DMARC. 처리방침에 처리 위탁·국외 이전 고지 |

사용자 위치는 기기(브라우저) 안에서만 쓰고 서버로 보내지 않는다. 위치정보법 신고 대상이 되지 않게 하기 위해서다.

## 3. 컨테이너 뷰

```mermaid
flowchart LR
  browser["브라우저<br/>(Nuxt 화면, MapLibre)"]
  hosting["CloudFront<br/>CDN·인증서·도메인"]
  subgraph aws["AWS 서울(ap-northeast-2)"]
    alb["내부 ALB<br/>(사설 서브넷, VPC 원본)"]
    subgraph run["ECS Fargate 서비스 (한 작업 정의 개정)"]
      nuxt["Nuxt 4 컨테이너<br/>(받는 컨테이너, :8080)<br/>서버 렌더링 + /api 프록시"]
      spring["Spring Boot 4.2 사이드카<br/>(127.0.0.1:8081)<br/>업무 API"]
    end
    jobs["ECS 일회성 작업<br/>인허가 동기화·백업·메일 발송·정리"]
    scheduler["EventBridge Scheduler"]
    sql[("RDS<br/>PostgreSQL 18 + PostGIS 3.6<br/>사설 서브넷")]
    gcs[("S3<br/>PMTiles·백업·내보내기")]
    secrets["Secrets Manager"]
    obs["CloudWatch Logs·지표·알림<br/>CloudTrail"]
  end
  mailgun["Mailgun"]
  idp["카카오·Google"]

  browser -- "HTTPS www.matfollow.com" --> hosting
  hosting -- "모든 요청(__session 쿠키만 통과)" --> alb
  alb --> nuxt
  nuxt -- "localhost /api" --> spring
  hosting -- "지도 타일(HTTP Range)" --> gcs
  spring -- "사설 서브넷, TLS<br/>역할 비밀번호" --> sql
  jobs -- "사설 서브넷, TLS" --> sql
  scheduler --> jobs
  jobs --> gcs
  jobs --> mailgun
  spring --> idp
  spring --> secrets
  jobs --> secrets
  run --> obs
  jobs --> obs
```

| 컨테이너 | 기술 | 책임 | 하지 않는 것 |
| --- | --- | --- | --- |
| CloudFront + 내부 ALB | CloudFront(VPC 원본), ALB | TLS, 도메인, CDN 캐시, 모든 요청을 ECS 작업의 Nuxt로 전달 | 원본에 쿠키는 `__session`만 넘김. 원본 응답 60초 제한 |
| Nuxt 컨테이너 | Nuxt 4(Vue 3, TypeScript strict), Nitro 서버 | 공개 페이지 서버 렌더링, 화면 자산 제공, `/api/**`를 Spring으로 그대로 넘김, 보안 헤더 | 업무 규칙, DB 접근, 세션 판단(쿠키를 그대로 넘길 뿐) |
| Spring 사이드카 | Spring Boot 4.2, Java 25, Spring Security 7, MyBatis, Flyway(실행 안 함) | 업무 API(`/api/v1/**`), 인증·인가, 입력 검증, 트랜잭션, OpenAPI 문서 생성 | 밖에서 직접 받기(127.0.0.1만), 정기 작업, 백그라운드 스레드 작업 |
| 정기 작업 | 오픈 전에는 API 안의 예약 작업과 서버의 systemd 타이머(`pg_dump`), 마이그레이션은 같은 `api` 이미지의 일회성 실행([0027](../decisions/0027-single-ec2-before-launch.md)). 서버를 늘리면 잠금이나 별도 작업으로 옮김 | 인허가 동기화, 매일 `pg_dump` 백업, 메일 발송(아웃박스), 보관 기한 정리, 근거 링크 점검, Flyway 마이그레이션 | 사용자 요청 처리 |
| RDS for PostgreSQL | PostgreSQL 18, PostGIS 3.6, pg_trgm, pgAudit, pg_cron | 데이터 원본, 제약·트리거로 업무 규칙 보장, 자동 백업·시점 복구 | 공개 접근(끔) |
| S3 | 버킷 셋: 지도 타일, 백업·감사 로그(Object Lock), 개인정보 내보내기(3일 수명) | 정적 파일 | — |
| Secrets Manager | — | OAuth 클라이언트 비밀, Mailgun 키, 서명 키, DB 역할 비밀번호 | — |

웹과 API를 한 ECS 작업에 묶은 이유와 다른 안은 [0005](../decisions/0005-hosting-on-google-cloud.md)(처음 결정)와 [0025](../decisions/0025-hosting-on-aws.md)(AWS로 옮김)에 있다. 핵심은 같은 작업 안에서 localhost로 통신해 네트워크 홉과 CORS가 없고, 한 작업 정의 개정으로 함께 배포·롤백된다는 점이다. Nuxt는 Spring의 시작 검사(readiness)가 통과한 뒤 뜨도록 컨테이너 시작 순서를 건다.

## 4. 동작 뷰: 주요 요청 흐름

### 4.1 공개 페이지(가게 페이지) 첫 방문

```mermaid
sequenceDiagram
  autonumber
  participant B as 브라우저
  participant H as CloudFront(CDN)
  participant N as Nuxt(서버 렌더링)
  participant S as Spring API
  participant D as RDS
  B->>H: GET /p/{publicId}/{상호}
  alt 캐시에 있음(5분 이내)
    H-->>B: 200 HTML (캐시)
  else 캐시에 없음
    H->>N: GET /p/{publicId}/{상호}
    N->>S: GET http://127.0.0.1:8081/api/v1/places/{publicId}<br/>(traceparent 전달)
    S->>D: SELECT(공개 조건, 노출 조치 확인)
    D-->>S: 가게·근거·영업시간
    S-->>N: 200 JSON (ETag, Cache-Control)
    N-->>H: 200 HTML (Cache-Control: public, s-maxage=300)
    H-->>B: 200 HTML
  end
  Note over N: 상호 부분이 다르면 바른 주소로 301,<br/>숨김 조치면 404, 폐업이면 폐업 표시와 근처 가게
```

- 공개 페이지 응답은 쿠키를 만들지 않고, 로그인하지 않은 방문에는 세션을 만들지 않는다. CloudFront 캐시 키에 `__session` 쿠키를 넣기 때문에, 세션이 없어야 방문자들이 같은 캐시를 쓴다.
- 근거를 공개하면 늦어도 5분 안에 반영된다. 특정 배포처의 즉시 재생성 기능에는 기대지 않는다.

### 4.2 화면에서 부르는 API(지도 핀)

```mermaid
sequenceDiagram
  autonumber
  participant B as 브라우저(MapLibre)
  participant H as CloudFront
  participant N as Nuxt(Nitro routeRules proxy)
  participant S as Spring API
  participant D as RDS
  B->>H: GET /api/v1/map/pins?bbox=…&zoom=…
  H->>N: 전달
  N->>S: 그대로 프록시(헤더·쿠키 유지)
  S->>D: ST_MakeEnvelope + GiST 인덱스
  D-->>S: 공개 가게 좌표
  S-->>B: 200 application/geo+json (FeatureCollection)
  Note over B: 화면이 핀을 묶어(clustering) 그린다
```

### 4.3 운영자 로그인(2단계 인증)

```mermaid
sequenceDiagram
  autonumber
  participant B as 운영자 브라우저
  participant S as Spring Security
  participant P as 카카오·Google
  participant D as RDS
  B->>S: GET /api/oauth2/authorization/{kakao|google}
  S-->>B: 302 공급자 로그인
  B->>P: 로그인·동의
  P-->>B: 302 /api/login/oauth2/code/{id}?code=…
  B->>S: 코드 전달
  S->>P: 토큰 교환, 사용자 번호(sub) 확인
  S->>D: user_identities(provider, subject) → users.id<br/>활성 admins 행 확인
  alt 등록되지 않은 계정
    S-->>B: 로그인 거부(행을 만들지 않음)
  else 등록된 운영자
    S->>D: 세션 생성(auth.spring_session), 세션 번호 교체
    S-->>B: Set-Cookie: __session (HttpOnly, Secure, SameSite=Lax)<br/>요소 1개(OAuth2)만 있는 세션
    B->>S: 패스키 인증(WebAuthn)
    S->>D: auth.user_credentials 확인
    S-->>B: 요소 2개(OAuth2 + WebAuthn) 세션 → /api/v1/admin/** 통과
  end
```

- 두 요소를 모두 거치지 않은 세션으로 `/api/v1/admin/**`를 부르면 403 `MFA_REQUIRED`다. Spring Security 7의 다요소 인증(`FactorGrantedAuthority`)으로 OAuth2 로그인 요소와 WebAuthn 요소를 함께 요구한다([0004](../decisions/0004-authentication.md)).
- 역할·권한은 세션에 넣지 않고 요청마다 DB(`admins`, `role_permissions`)에서 확인한다. 그래서 관리자 해제가 바로 반영된다.
- OAuth2·WebAuthn 엔드포인트는 Spring Security 기본 경로 앞에 `/api`를 붙여 Nuxt 프록시를 거치게 한다(정확한 경로는 M4에서 확정).

### 4.4 문의 접수와 메일 발송(트랜잭션 아웃박스)

```mermaid
sequenceDiagram
  autonumber
  participant B as 방문자
  participant S as Spring API
  participant D as RDS
  participant J as 메일 Job
  participant M as Mailgun
  B->>S: POST /api/v1/inquiries (Origin 확인, 허니팟, 요청 제한)
  S->>D: BEGIN<br/>INSERT inquiries<br/>INSERT mail_outbox(접수 확인)<br/>COMMIT
  S-->>B: 202 접수
  loop EventBridge Scheduler가 주기적으로 실행
    J->>D: queued이고 next_attempt_at이 지난 행
    J->>M: 발송(연결 2초·응답 5초 제한)
    alt 성공
      J->>D: status = sent, purge_after = +7일
    else 실패
      J->>D: attempts + 1, next_attempt_at 뒤로(한도 넘으면 failed)
    end
  end
```

Mailgun이 멈춰도 문의 접수는 성공한다. 메일 요청과 업무 데이터가 같은 트랜잭션에서 저장되므로 "저장은 됐는데 메일 요청이 사라지는" 일이 없다.

### 4.5 인허가 동기화(매일)

```mermaid
sequenceDiagram
  autonumber
  participant C as EventBridge Scheduler
  participant J as 인허가 Job
  participant O as 공공데이터포털
  participant D as RDS
  C->>J: 매일 실행
  J->>D: INSERT sync_runs(job=license, status=running)
  J->>O: 변경분 조회(재시도 최대 3번, 간격 늘림)
  O-->>J: 인허가 행(EPSG:5174)
  J->>D: license_places UPSERT(source_updated_at이 바뀐 행만)
  J->>D: 연결된 가게의 영업 상태가 바뀌었으면<br/>INSERT place_status_events(source=license)
  Note over D: 트리거가 places.status를 맞춤
  J->>D: 직접 등록 가게와 상호·주소가 같은 새 인허가 →<br/>place_license_candidates(pending)
  J->>D: UPDATE sync_runs(status=ok, 건수)
  Note over J: 실패하면 status=failed + 오류 로그 → 알림
```

## 5. 컴포넌트 뷰: API 내부 구조

메인 클래스는 `com.matfollow`, 바로 아래 패키지 하나가 모듈 하나다([0002](../decisions/0002-monorepo-and-stack.md)). 모듈 경계는 Spring Modulith 검증 시험이 CI에서 막는다.

```mermaid
flowchart TB
  subgraph shared["shared (공통)"]
    errors["오류 응답(ProblemDetail)"]
    ip["클라이언트 IP 함수"]
    http["외부 HTTP 기본 시간 제한"]
    ids["public_id 생성·검증"]
    page["목록 토큰(pageToken)"]
  end
  subgraph place["place (가게·인허가)"]
    p_api["공개 API: 가게, 지도 핀, 지역, 검색"]
    p_admin["운영 API: 가게 등록·수정, 인허가 매칭, 상태 이력"]
  end
  subgraph content["content (플랫폼·출연자·콘텐츠·근거)"]
    c_api["공개 API: 영상, 출연자, 영상 링크로 찾기"]
    c_admin["운영 API: 대기열, 콘텐츠·근거 입력, 공개"]
    parser["플랫폼별 링크 해석"]
  end
  subgraph operation["operation (운영)"]
    o_api["공개 API: 문의·제보, 행동 로그, 사이트 설정·문서"]
    o_admin["운영 API: 문의, 노출 조치, 관리자·권한, 활동 기록, 설정"]
    audit["활동 기록 남기기"]
    outbox["메일 아웃박스 쓰기"]
  end
  content -- "가게 찾기·공개 가능 여부" --> place
  operation -- "노출 조치 대상 가게" --> place
  place -- "노출 조치 확인" --> operation
  place & content & operation --> shared
```

모듈 안의 계층은 `web`(컨트롤러, 요청·응답 record) → `application`(서비스, 트랜잭션 경계) → `domain`(순수 Java 규칙) · `persistence`(MyBatis 매퍼, XML은 `src/main/resources/mapper/<모듈>/`)이다. 다른 모듈은 바깥 패키지(예: `com.matfollow.place`)의 public 타입이나 Spring 이벤트로만 부른다. 모듈 사이 의존 방향은 실제 기능 코드가 생길 때 정한다(M3 PR 142의 결정 기록 0011). 위 그림의 화살표는 예상 방향이고, `place` ↔ `operation`처럼 양방향이 생기면 이벤트로 끊는다.

## 6. 정보 뷰

DB 구조와 표 정의는 [데이터베이스 설계서](database-design.md)가 다룬다. 시스템 관점에서 중요한 점만 적는다.

| 주제 | 결정 | 근거 |
| --- | --- | --- |
| 원본 | Flyway SQL이 스키마의 유일한 원본. 앞으로만 감 | [0003](../decisions/0003-database-and-data-access.md) |
| 스키마 | `app`(앱 표, 확장), `auth`(로그인 공식 표) | [0008](../decisions/0008-database-roles-and-local-db.md), [0010](../decisions/0010-phase1-schema-migration.md) |
| DB 역할 | 마이그레이션 역할이 표를 소유하고 API는 실행 역할로 붙음. 운영도 같은 역할 이름에 비밀번호(Secrets Manager) | [0008](../decisions/0008-database-roles-and-local-db.md) |
| 데이터 접근 | MyBatis, `#{}`만(`${}` 금지), 결과는 Java record, 매퍼 쿼리마다 Testcontainers 시험 | [0003](../decisions/0003-database-and-data-access.md) |
| 연결 수 | ECS 최대 4작업 × Hikari 풀 5 = 20. RDS 최대 연결(인스턴스 메모리로 정해짐, `db.t4g.small` 약 200) 안에서 정기 작업·개발자 접속과 여유 20%를 남김 | 설계 문서 "용량과 복원력 기준" |
| 지도 데이터 | 다녀간 가게 핀은 API가 GeoJSON으로, 전국 식당 회색 점(Phase 2)은 Job이 만든 PMTiles 정적 파일로 | 설계 문서 기술 스택 |

## 7. 배포 뷰

| 환경 | 웹·API | DB | 용도 |
| --- | --- | --- | --- |
| 로컬 | 개발자 PC(`npm run dev`, `./mvnw -pl api spring-boot:run -Dspring-boot.run.profiles=local`) | `compose.yaml`의 `postgis/postgis:18-3.6`. 시험은 Testcontainers로 매번 새 DB | 개발 |
| 운영(오픈 전) | CloudFront → EC2 한 대의 Docker Compose(`proxy` → `web` → `api`, `web`은 `api`와 네트워크 공간 공유) | 같은 서버의 `postgis/postgis:18-3.6` 컨테이너(EBS) | 서비스 |
| 운영(키운 뒤) | CloudFront → 내부 ALB → ECS 서비스(최소 1, 최대 4작업) | RDS | [0027](../decisions/0027-single-ec2-before-launch.md)의 키우는 조건이 올 때 |

미리보기 환경은 두지 않는다. Spring 프로필은 `local`·`prod`를 쓴다(`preview`는 코드에만 남음). 배포 흐름은 다음과 같고, 자세한 절차는 배포 가이드가 다룬다.

```mermaid
flowchart LR
  pr["PR"] --> ci["CI: 형식·린트·타입·시험<br/>OpenAPI 비교·비밀 값 검사"]
  ci --> merge["main에 스쿼시 합치기"]
  merge --> build["이미지 빌드(web·api)<br/>AOT 캐시 포함"]
  build --> ar["ECR"]
  ar --> ssm["SSM Run Command로<br/>서버의 배포 스크립트 실행"]
  ssm --> migrate["Flyway 마이그레이션<br/>(추가형만)"]
  migrate --> up["docker compose up -d<br/>서버 안 연기 시험"]
  up -. "실패·문제 시" .-> rollback["이전 SHA로 다시 up"]
```

GitHub Actions는 액세스 키 없이 OIDC로 AWS IAM 역할을 받아 배포한다. 컨테이너를 바꾸는 30초가량 응답이 끊길 수 있다(0027의 나쁜 점). 인프라 설정은 Terraform PR로만 바꾼다. DB 되돌리기는 새 마이그레이션으로만 하고, 열·표 삭제는 "추가 → 코드 전환 → 삭제" 두 번의 배포로 나눈다.

## 8. 보안 뷰

점검 기준은 OWASP ASVS 5.0.0 레벨 2와 ISMS-P 보호대책을 합친 점검표다. 아래는 층별로 어디서 무엇을 막는지 정리한 것이다.

| 층 | 통제 | 설명 |
| --- | --- | --- |
| 앞단 | HTTPS만, HSTS | CloudFront(표준 DDoS 보호 포함). 회원 기능을 열거나 비정상 대량 요청이 보이면 AWS WAF를 CloudFront에 붙임(코드 변경 없음) |
| 네트워크 | Spring은 127.0.0.1만, ALB와 RDS는 사설 서브넷만, 작업 보안 그룹은 ALB에서만 받음 | 밖에서 API와 DB에 바로 닿는 길이 없음. 개발자는 필요할 때만 Session Manager 포트 포워딩과 사람별 계정으로 DB 접속 |
| 출처 | 같은 출처(www.matfollow.com), CORS 열지 않음 | 다른 출처의 요청은 브라우저가 막음 |
| 인증 | 서버 세션(Spring Session JDBC), `__session` 쿠키(HttpOnly·Secure·SameSite=Lax), 운영자 2단계 인증 | 토큰을 브라우저에 두지 않는 BFF 방식. 30분 유휴·12시간 절대 만료, 로그인 때 세션 번호 교체 |
| CSRF | 세션 저장 CSRF 토큰 + `GET /api/v1/csrf` + `X-XSRF-TOKEN` 헤더. 세션 없는 쓰기는 `Origin`·`Sec-Fetch-Site` 확인 | CloudFront가 원본에 `__session`만 넘겨 쿠키 방식 CSRF 토큰을 쓸 수 없음 |
| 인가 | 경로 기본 거부, 메서드 단위 `@PreAuthorize`, 권한 `자원.동작`을 요청마다 DB에서 확인 | 권한 시험표(모든 API × 4가지 사용자)가 CI에서 돎 |
| 입력 | Bean Validation → DB CHECK·제약 | 이름은 NFC로 바꿔 저장, 사용자 글은 일반 텍스트로만 표시(`v-html` 금지) |
| 자동화 방지 | 로그인 없는 쓰기: IP별 1분 제한(메모리), 서비스 전체 1시간 한도(DB 행 수), 허니팟·최소 작성 시간 | IP는 저장하지 않음 |
| 화면 | CSP(보고 모드 → 차단), nosniff, `frame-ancestors 'none'`, Referrer-Policy | Nuxt가 응답 헤더로 붙임 |
| 비밀 값 | Secrets Manager, gitleaks CI 검사, `.env`는 커밋하지 않음 | Terraform 코드·상태에 비밀 값을 적지 않음 |
| 클라우드 권한 | 용도별 IAM 역할(실행·작업·배포·스케줄러·Terraform), 최소 권한, 액세스 키 없음, 사람은 MFA | 권한 변경은 CloudTrail 기록을 3년 보관 |
| 감사 | 운영자 행동은 `admin_audit_logs`(쌓기만), 개발자 DB 접속은 pgAudit | 개인정보의 안전성 확보조치 기준 |

클라이언트 IP는 함수 하나에서 정한다. CloudFront가 붙이는 `CloudFront-Viewer-Address`(IP와 포트)를 쓰고, 원본 요청 정책으로 이 헤더를 넘긴다(M6에서 실제 요청으로 확인). 앞단을 건너뛴 요청은 이 헤더를 꾸밀 수 있으므로 IP별 제한은 보조이고, 서비스 전체 한도가 마지막 방어다.

## 9. 용량 뷰

| 단계 | 사용자 규모 | 구성 |
| --- | --- | --- |
| 오픈 | 월 방문자 1천~수만 명 | 이 문서의 구성 그대로. 공개 페이지는 CDN 캐시가 대부분을 받음 |
| 회원 기능(Phase 2) | — | 필요 비용안: DB 사양 올림(`db.t4g.medium` 이상), AWS WAF, 별도 미리보기 DB([0025](../decisions/0025-hosting-on-aws.md)) |
| 수십만 명 | — | DB 사양 올림, 읽기 복제본, 행동 로그 월별 파티션·분리, 필요하면 웹과 API를 두 ECS 서비스로 나눔(플랫폼은 그대로) |

확장 규칙:

- DB 연결: `ECS 최대 작업 수 × Hikari 풀 + 정기 작업 연결 + 여유 20% ≤ max_connections`. 최대 대수를 늘리면 다시 계산한다. 한도를 넘는 요청은 기다리다 503으로 끝나게 하고 DB를 넘치게 하지 않는다.
- 외부 호출: 모든 HTTP 호출에 연결 2초·응답 5초 시간 제한을 명시한다. 정기 작업 재시도는 간격을 늘려 가며 3번까지다.
- 행동 로그: 화면이 10건마다 또는 페이지를 떠날 때 `sendBeacon`으로 묶어 보내고, API는 그 요청 안에서 여러 줄을 한 번에 넣는다. 넣기에 실패해도 화면 동작에는 영향이 없다.

## 10. 운영 뷰: 가용성, 백업, 복구

| 항목 | 목표·설정 |
| --- | --- |
| 가용성 | 공개 API 월 99.5% 이상, 5xx 비율 1% 미만(시작값, 오픈 뒤 한 달 실측으로 조정) |
| 응답 시간 | p95 일반 API 300ms, 지도 핀 500ms 이하 |
| 웹 성능 | Core Web Vitals 기준(LCP 2.5초, INP 200ms, CLS 0.1, 75번째 백분위수) |
| 백업 | 매일 EBS 스냅숏(7개) + 매일 `pg_dump`를 별도 S3 버킷에(일별 30일, 월별 12개월). RDS로 옮기면 자동 백업·시점 복구 |
| 복구 목표 | 오픈 전 데이터 손실 24시간 이내(RPO, 시점 복구 없음), 복구 4시간 이내(RTO). RDS로 옮기면 RPO 몇 분 |
| 복구 시험 | 분기마다 덤프와 스냅숏을 임시 DB·볼륨에 되살려 확인한 뒤 지움 |
| 점검 모드 | 운영 설정 하나로 쓰기 API를 503으로 막고 읽기만 엶 |
| 롤백 | 이전 커밋 SHA의 이미지로 다시 `docker compose up`(화면과 API가 함께 돌아감). 배포 스크립트가 연기 시험 실패 시 스스로 되돌림 |

### 10.1 관측

새 플랫폼을 더하지 않고 AWS 안(CloudWatch)에서 본다.

| 신호 | 방법 |
| --- | --- |
| 로그 | Spring Boot 구조화 로그(JSON)를 `awslogs`로 CloudWatch Logs에 보냄. 경로·상태·시간·회원 번호만 남기고 토큰·이메일·위치·요청 본문은 남기지 않음 |
| 추적 | W3C `traceparent`로 Nuxt → Spring을 잇고, 같은 추적 번호를 로그와 오류 응답의 `traceId`에 넣음. 추적 전송(OpenTelemetry)과 받는 곳은 M6에서 정함 |
| 오류 | 서버 예외는 CloudWatch Logs 지표 필터로 세고 Logs Insights로 모아 봄. 화면 오류는 `POST /api/v1/client-errors`로 같은 로그에 모음 |
| 지표 | Actuator + Micrometer. 알림은 EC2·CloudFront 기본 지표, CloudWatch 에이전트(메모리·디스크), 로그 기반 지표로 검 |
| 상태 확인 | Actuator liveness·readiness를 127.0.0.1에서만 열고 Compose 컨테이너 상태 검사에 연결 |
| 알림 | 가용성 검사 연속 실패, 5xx 5분간 2% 초과, p95 목표의 2배 10분 초과, 정기 작업 실패, 서버 디스크·메모리 80%, 예산 50·90·100% |

## 11. 기술 스택과 버전

| 층 | 선택 | 저장소 기준 버전 |
| --- | --- | --- |
| 웹 | Nuxt 4, Vue 3, TypeScript strict | Nuxt 4.7, Vue 3.5, TypeScript 6, Node.js 24 LTS |
| 지도 | MapLibre GL JS + PMTiles(S3 + CloudFront) | 4단계에서 도입 |
| API | Spring Boot 4.2, Java 25, Spring Security 7, Spring Framework 7 | Spring Boot 4.2.0 |
| DB 접근 | MyBatis Spring Boot Starter | 4.1.0([0007](../decisions/0007-code-format-and-ci-gates.md)) |
| 마이그레이션 | Flyway(Spring Boot 관리 버전) | — |
| DB | PostgreSQL 18 + PostGIS 3.6 | `postgis/postgis:18-3.6` |
| 빌드 | Maven(Wrapper 3.9.16), npm | — |
| 시험 | JUnit 6 + Testcontainers, Vitest, Playwright | — |
| API 문서 | OpenAPI 3.1, springdoc-openapi 3.2.1(UI 없음), oasdiff 1.42.0, openapi-typescript(M4) | [0014](../decisions/0014-openapi-contract-and-web-types.md) |
| 배포 | ECS Fargate, ALB, CloudFront, RDS, EventBridge Scheduler, ECR, Secrets Manager, Terraform | M6([0025](../decisions/0025-hosting-on-aws.md)) |
| 메일 | Mailgun(무료 하루 100통, 넘으면 Basic) | — |

## 12. 결정 근거(Architecture Rationale)

ISO/IEC/IEEE 42010은 아키텍처 결정과 그 근거를 설명서에 담게 한다. 맛팔로우는 결정마다 MADR 형식의 결정 기록을 남기므로, 이 장은 결정과 한 줄 근거, 그 결정이 영향을 주는 관심사만 적고 자세한 근거·버린 대안은 결정 기록을 가리킨다.

| 결정 | 한 줄 근거 | 관심사 | 결정 기록 |
| --- | --- | --- | --- |
| 결정을 MADR로 기록 | 결정이 한곳에 쌓이고 문서끼리 같은 사실을 다시 쓰지 않음 | 유지보수 | [0001](../decisions/0001-record-decisions-with-madr.md) |
| 모노레포, Nuxt 4 + Spring Boot 4.2 + Java 25, 기능별 모듈 | 마이그레이션·API·OpenAPI·화면 타입이 한 PR에 들어가야 계약이 어긋나지 않음. 개발자가 익숙한 스택 | 유지보수, 장애 대응 | [0002](../decisions/0002-monorepo-and-stack.md) |
| PostgreSQL 18 + PostGIS 3.6(RDS), Flyway SQL, MyBatis | 좌표·이름 검색을 표준 확장으로, 관리형이면서 일반 PostgreSQL이라 옮길 수 있음 | 데이터 정확성, 비용, 이식성 | [0003](../decisions/0003-database-and-data-access.md) |
| 로그인은 Spring Security가 직접(운영자는 패스키 2단계) | 회원 번호를 업체에 묶지 않고 사용자 수 요금이 없음 | 보안, 비용 | [0004](../decisions/0004-authentication.md) |
| ECS Fargate 작업 하나(Nuxt + Spring 사이드카) + CloudFront, Terraform | localhost 통신으로 홉·CORS가 없고 한 개정으로 함께 배포·롤백. 채용 시장에서 가장 많이 쓰는 클라우드 | 성능, 운영 부담 | [0025](../decisions/0025-hosting-on-aws.md)(0005를 대체) |
| GitHub flow, 스쿼시 합치기, 영어 Conventional Commits | `main` 기록이 PR 단위로 깔끔하고 되돌리기 쉬움 | 유지보수 | [0006](../decisions/0006-branch-commit-and-dependency-rules.md), [0009](../decisions/0009-squash-merge-and-english-commits.md) |
| 형식·린트·타입·시험·비밀 값 검사를 CI 관문으로 | 규칙을 사람이 아니라 도구가 막음 | 품질, 보안 | [0007](../decisions/0007-code-format-and-ci-gates.md) |
| DB 역할 분리(마이그레이션 / 실행) | API가 뚫려도 표 구조를 바꿀 수 없음 | 보안 | [0008](../decisions/0008-database-roles-and-local-db.md) |
| Phase 1 스키마 35개, 로그인 공식 표는 `auth` 스키마 | 쓰지 않는 표를 미루고 앱 표와 라이브러리 표를 섞지 않음 | 데이터 정확성, 백업 | [0010](../decisions/0010-phase1-schema-migration.md) |

### 12.1 뷰 사이의 대응(Correspondences)

42010의 대응 규칙은 서로 다른 뷰의 요소가 어떻게 이어지는지 밝히는 것이다. 한 뷰를 고치면 대응하는 뷰도 같은 PR에서 고친다.

| 뷰 A의 요소 | 뷰 B의 요소 | 대응 규칙 |
| --- | --- | --- |
| 컴포넌트 뷰의 모듈(`place`·`content`·`operation`) | 정보 뷰의 표 | 한 표의 쓰기 주인은 모듈 하나([데이터베이스 설계서](database-design.md) 4장의 "모듈" 열) |
| 컴포넌트 뷰의 모듈 | 컨테이너 뷰의 Spring 사이드카 | 모든 모듈은 Spring 사이드카 하나 안에서 돈다. 정기 작업도 오픈 전에는 같은 API 안의 예약 작업이다([0027](../decisions/0027-single-ec2-before-launch.md)) |
| 동작 뷰의 요청 흐름 | [API 명세서](api-specification.md)의 엔드포인트 | 그림의 모든 API 호출은 API 명세서 8·9장에 있다 |
| 보안 뷰의 통제 | 컨테이너 뷰의 컨테이너 | 통제마다 지키는 컨테이너가 하나 이상 있다(예: CSRF → Spring, CSP → Nuxt, 사설 서브넷 → RDS) |
| 정보 뷰의 상태 값 | [상세 설계서](software-design-description.md)의 상태 전이 | DB CHECK 목록이 상태의 원본이고, 상세 설계서의 전이는 그 안에서만 움직인다 |
| 운영 뷰의 지표·알림 | 컨테이너 뷰의 ECS 서비스·RDS·일회성 작업 | 알림은 컨테이너 기본 지표와 로그 기반 지표로 건다 |

## 13. 위험과 남은 확인

| 위험·확인 | 대응 | 언제 |
| --- | --- | --- |
| 패스키 + OAuth2 다요소 인증은 Spring Security 7의 새 기능이라 예제가 적음 | M4를 가장 길게 잡고 ASVS 인증·세션 항목을 시험으로 만듦 | M4 |
| `CloudFront-Viewer-Address`가 ALB·Nuxt를 거쳐 Spring까지 그대로 오는지 | 실제 요청으로 확인. IP가 틀리면 IP별 제한을 끄고 서비스 전체 한도만 씀 | M6 |
| Spring 사이드카 시작 시간이 배포·확장을 늦춤 | Spring Boot AOT 캐시(Java 25), 최소 1대 상시 | M6 |
| CloudFront 원본 응답 60초 제한 | 엑셀 일괄 등록 같은 긴 작업은 Job으로 돌리고 화면이 진행 상태를 물음 | 3단계 |
| 공휴일을 반영한 영업일 계산(문의 처리 기한) | 공휴일 목록을 운영 설정에 두고 해마다 갱신(한국천문연구원 특일 정보 등 공공데이터를 출처로) | 4단계 |
| 콘텐츠 공급(오픈 때 300곳) | 입력 도구를 화면보다 먼저 만들고, 콘텐츠 수집은 1단계부터 스프레드시트로 | 3단계 |
