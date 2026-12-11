---
status: accepted(만료 세션 정리 방법은 0027로 대체)
date: 2026-12-10
---

# 운영자 로그인과 세션: 카카오·Google OIDC, 서버 세션, 기본 거부

## 맥락과 문제

[0004](0004-authentication.md)는 운영자 로그인을 Spring Security 7(OAuth2 Client, Spring Session JDBC, WebAuthn)로 하고 쿠키는 `__session`으로 정했다. 개발 1단계 M4 PR A에서 첫 요소(소셜 로그인)와 세션을 만들면서 공식 문서와 라이브러리 소스로 세부를 정해야 했다. 기준은 Spring Security 7.2 참조 문서, OpenID Connect Core 1.0, OAuth 2.0 Security BCP(RFC 9700), OWASP Session Management·CSRF Prevention Cheat Sheet, 카카오 로그인 REST API 문서다.

## 결정

### 소셜 로그인

- 카카오·Google 모두 OpenID Connect로 붙고 `scope`는 `openid`뿐이다. 이메일·프로필을 요청하지 않으므로 UserInfo 끝점도 부르지 않는다(개인정보 최소 수집, FR-AUTH-07의 방향과 같음).
- 인가 요청에는 `state`, `nonce`(Spring Security 기본), PKCE `S256`을 늘 붙인다. PKCE는 기밀 클라이언트에도 권장된다(RFC 9700 2.1.1). Spring Security의 `ClientSettings.requireProofKey(true)`로 켠다.
- ID 토큰의 서명·대상·만료·nonce는 Spring Security가 확인하고, 발급자(`iss`)는 등록에 적은 값과 같아야 한다. Spring Boot의 `issuer-uri`는 앱이 시작할 때 공급자에 discovery를 요청하므로(공급자가 느리거나 막히면 앱이 뜨지 않는다) 쓰지 않고, 끝점은 설정에 적고 발급자는 `matfollow.login.issuer-uris`로 넣는다. 카카오는 `https://kauth.kakao.com`, Google은 Spring Security 기본값(`https://accounts.google.com`)이다. 발급자가 없는 등록이 있으면 앱이 시작하지 않는다.
- 카카오 토큰 요청은 `client_secret_post`다. 카카오 discovery 문서가 지원하는 방식이 이것뿐이다.
- 검증된 `(공급자, sub)`로 `user_identities`(연결 살아 있음) → `users`(활성) → `admins`(지금 유효)를 찾는다. 없으면 `operator_not_registered`로 거부하고 행을 만들지 않는다(POL-ACCT-07). 공급자의 `sub`는 로그에 남기지 않는다.
- 로그인 뒤 공급자의 접근 토큰은 저장하지 않는다. 운영자 로그인은 본인 확인에만 공급자를 쓴다. Spring Boot 기본(`InMemoryOAuth2AuthorizedClientService`)은 인스턴스 메모리에 토큰을 쌓으므로 버리는 저장소로 바꿨다.
- 성공하면 `last_login_at`과 활동 기록(`action = 'login'`)을 한 트랜잭션에 남긴다. 클라이언트 IP를 읽지 못하면 접속기록을 남길 수 없으므로 로그인을 취소한다(앞단 설정 오류를 바로 드러낸다).
- 로그인 경로는 Spring Security 기본 경로에 `/api`를 붙인다: `/api/oauth2/authorization/{kakao|google}`, `/api/login/oauth2/code/{registrationId}`, `/api/logout`. 콜백 주소의 앞부분은 `matfollow.login.base-url`(운영 `https://www.matfollow.com`)이다. Nuxt를 거치면 API가 보는 Host가 사용자 주소와 달라 `{baseUrl}`을 믿을 수 없기 때문이다.

### 세션

- Spring Session JDBC, 표는 `auth.spring_session`(Flyway가 만들고 앱은 만들지 않음). `principal_name`은 회원 번호(`users.id`)라서 한 사람의 세션을 모두 찾을 수 있다.
- 쿠키는 `__session`, `Path=/`, `HttpOnly`, `Secure`, `SameSite=Lax`. Spring Boot의 `server.servlet.session.cookie.*`는 내장 서버에서만 적용되고 MockMvc 시험에는 적용되지 않아, 시험과 운영이 같도록 `DefaultCookieSerializer` 빈으로 정한다.
- 30분 유휴 만료는 `spring.session.timeout`, 12시간 절대 만료는 로그인 시각을 세션 속성에 두고 필터가 요청마다 비교한다(OWASP Session Management Cheat Sheet의 Absolute Timeout). 로그인 때 세션 번호를 바꾼다(Spring Security 기본 `changeSessionId`).
- 요청마다 그 사람이 아직 활성 운영자인지 DB에서 확인하고, 아니면 세션을 끝낸다(FR-AUTH-04). 권한 판정(F-15)은 PR C에서 이 확인 결과를 쓴다.
- 만료된 세션 행은 설계대로 DB의 pg_cron이 지우고(M6에서 등록), Spring Session의 앱 안 정리 작업(기본 1분마다)은 끈다(`cleanup-cron: "-"`). Cloud Run은 요청을 처리할 때만 CPU를 주므로 앱 안의 예약 작업을 믿을 수 없다(아키텍처 설계서 "요청 밖에서 일하지 않는다"). pg_cron이 생기기 전에도 Spring Session은 읽을 때 만료를 확인해 만료된 세션을 쓰지 않는다. (오픈 전 EC2 한 대 배포에서는 서버가 늘 켜져 있어 앱 안의 정리 작업을 다시 켠다: [0027](0027-single-ec2-before-launch.md). 설정 변경은 배포 PR에서 한다.)
- 로그인하지 않은 요청에는 세션을 만들지 않는다. 401을 낼 때 요청을 세션에 저장하는 기본 동작(`RequestCache`)을 끈다. 세션은 로그인을 시작할 때(인가 요청 보관) 처음 생긴다.

### 접근 규칙과 오류

- 기본 거부. 로그인이 필요한 곳은 `/api/v1/admin/**`와 `/api/v1/csrf`, 공개는 그 밖의 `/api/v1/**`, 상태 확인과 API 문서만 따로 연다. 나머지(버전 없는 경로, 열지 않은 Actuator)는 401이다.
- "공개 API만 명시해서 연다"(API 명세서 7장)는 경로 규칙 대신 시험으로 지킨다: `PublicEndpointInventoryTests`가 모든 컨트롤러 경로를 모아, 로그인이 필요 없는 경로가 시험에 적은 공개 목록과 같은지 본다. 공개 API마다 보안 규칙을 한 줄씩 적는 방식보다 빠뜨릴 곳이 적고, 새 공개 API는 PR에서 목록 한 줄로 드러난다.
- 401·403은 보안 필터에서 Spring MVC 예외 처리기로 넘겨 다른 오류와 같은 ProblemDetail(`AUTHENTICATION_REQUIRED`, `CSRF_INVALID`, `PERMISSION_DENIED`)로 낸다. 컨트롤러 안에서 난 보안 예외는 예외 처리기가 삼키지 않고 Spring Security에 돌려준다(그래야 로그인하지 않은 요청이 500이나 403이 아니라 401이다).
- CSRF 토큰은 서버 세션에 두고(`HttpSessionCsrfTokenRepository`) 헤더는 `X-XSRF-TOKEN`, 화면은 `GET /api/v1/csrf`로 받는다. 응답 토큰은 Spring Security 기본(`XorCsrfTokenRequestAttributeHandler`)대로 요청마다 다르게 가려 BREACH를 막는다. 로그인 없는 공개 쓰기는 세션이 없으므로 CSRF 토큰 대신 출처 확인(API 명세서 7장)을 그 API와 함께 만든다.

### 시험

- 공급자는 WireMock 대신 시험 JVM 안의 가짜 OIDC 공급자(`FakeOidcProvider`, JDK `HttpServer` + Spring Security에 이미 있는 Nimbus)로 한다. 새 의존성 없이 실제 흐름(인가 요청 → 토큰 교환 → ID 토큰 서명 검증 → 콜백)을 거치고, PKCE와 nonce까지 확인한다.

## 결과

- 좋은 점:
  - 등록되지 않은 계정은 행을 남기지 않고, 공급자에게서 이메일·프로필·토큰을 받거나 보관하지 않는다.
  - 공급자가 느리거나 막혀도 API는 시작한다(discovery를 부르지 않음).
  - 오류 형식이 보안 필터와 컨트롤러에서 같다.
- 나쁜 점:
  - 세션에 Java 직렬화된 로그인 정보가 들어가므로, 로그인 정보 클래스(`OperatorPrincipal`)를 바꾸는 배포는 기존 세션을 읽지 못해 운영자가 다시 로그인해야 할 수 있다.
  - 공급자의 서명 키·끝점이 바뀌면 설정을 고쳐야 한다(키는 JWKS로 자동 갱신된다).
  - 로그인 시도의 IP별 요청 제한(TC-AUTH-012)은 요청 제한 기능과 함께 만든다.

## 확인 방법

- `OperatorLoginTests`: 인가 요청(openid·nonce·PKCE), 세션 쿠키 속성, 로그인 성공과 세션 번호 교체, 로그인 기록, 등록되지 않은·해제된·연결 끊긴·탈퇴한 계정 거부, 꾸민 `state` 거부.
- `OperatorSessionTests`: 401 ProblemDetail과 세션 없음, 내 정보와 권한, 해제 즉시 반영, 30분·12시간 만료, CSRF 토큰, 로그아웃.
- `PublicEndpointInventoryTests`, `OpenApiDocumentTests#loginRequiredOperationsNameTheSessionScheme`, `OperatorAccountMapperTests`.
