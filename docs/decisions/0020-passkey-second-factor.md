---
status: accepted
date: 2026-12-10
---

# 운영자 패스키 2단계 인증: Spring Security 다요소, 첫 패스키 예외, 등록은 운영 API로

## 맥락과 문제

[0004](0004-authentication.md)는 운영자가 소셜 로그인과 패스키(WebAuthn) 두 요소로 로그인한다고 정했고, [0019](0019-operator-login-and-session.md)는 첫 요소와 세션을 만들었다. 요구는 "운영 API는 두 요소를 거친 세션만 받고, 아니면 403 `MFA_REQUIRED`. 패스키 등록·해제는 두 요소를 거친 본인 세션에서만"(FR-AUTH-02), "패스키는 두 개 이상 두고, 모두 잃으면 다른 소유자 확인이나 일회용 명령으로 초기화한 뒤 다음 로그인 때 새로 등록"(POL-AUTH-06)이다. 개발 1단계 M4 PR B에서 이 규칙을 Spring Security 7.2의 다요소 인증과 WebAuthn 지원으로 만들면서 정할 것이 생겼다. 기준은 Spring Security 7.2 참조 문서(Multi-Factor Authentication, Passkeys)와 소스, W3C WebAuthn Level 3, NIST SP 800-63B-4, OWASP Session Management·Multifactor Authentication Cheat Sheet다.

## 결정

### 다요소 규칙

- 1단계(소셜 로그인)는 `FACTOR_AUTHORIZATION_CODE`, 2단계(패스키)는 `FACTOR_WEBAUTHN` 요소를 세션에 남긴다. 패스키 인증 필터는 Spring Security 7의 요소 병합(`setMfaEnabled(true)`)으로 1단계 요소를 이어받는다.
- `/api/v1/admin/**`는 `AuthorizationManagerFactories.multiFactor().requireFactors(두 요소)`로 지킨다. 요소가 모자라 거부되면 결과가 `FactorAuthorizationDecision`이고, 이를 403 `MFA_REQUIRED`로 바꾼다. 로그인하지 않았으면 그대로 401이다.
- 예외는 셋이다: `GET /api/v1/admin/me`(화면이 다음 단계를 고르려면 1단계 세션으로 불러야 함), 패스키 등록 두 경로(아래 첫 패스키 예외), 패스키 인증 두 경로(1단계 요소가 있어야 시작).
- `@EnableMultiFactorAuthentication`은 쓰지 않는다. 이 주석은 모든 요청에 요구 요소를 두거나 빈으로 등록된 인증 필터에 병합을 켜는데, 우리는 경로별 규칙만 필요하고 패스키 인증 필터는 빈이 아니라 병합을 직접 켠다.

### 패스키 인증(2단계)

- Spring Security의 `PublicKeyCredentialRequestOptionsFilter`와 `WebAuthnAuthenticationFilter`를 그대로 쓰고 경로만 `/api` 아래로 옮긴다: `POST /api/webauthn/authenticate/options`, `POST /api/login/webauthn`. `http.webAuthn()`은 경로를 바꿀 수 없어 필터를 직접 만들고, 접근 규칙을 먼저 거치도록 `AuthorizationFilter` 뒤에 둔다.
- 두 경로는 1단계 요소가 있는 세션에서만 연다(`hasAuthority(FACTOR_AUTHORIZATION_CODE)`). 패스키만으로 로그인하는 길은 열지 않는다.
- 인증 옵션은 로그인한 운영자의 패스키만 허용한다(Spring Security 기본). 등록한 패스키가 없으면 허용 목록이 비어 다른 운영자의 패스키도 서명 검증을 통과할 수 있으므로, 인증 결과의 이름이 1단계 운영자와 다르면 거부한다. 해제된 운영자도 거부한다.
- 성공하면 세션 번호와 CSRF 토큰을 새로 만들고(권한 상승 때 세션 고정 방지, OWASP) 204를 준다. 실패는 401 `PASSKEY_REJECTED`이고 1단계 세션은 그대로 둔다.
- 병합된 인증의 주체는 패스키 사용자로 바뀌므로, 요청마다 활성 운영자를 확인하는 필터는 주체 대신 이름(회원 id)을 본다. 두 인증 모두 이름이 회원 id다.

### 패스키 등록과 관리(운영 API)

- 등록은 Spring Security의 `WebAuthnRegistrationFilter` 대신 운영 API로 만든다: `POST /api/v1/admin/me/passkeys:createOptions`, `POST /api/v1/admin/me/passkeys`. 검증은 같은 `Webauthn4JRelyingPartyOperations`가 한다. 필터는 실패를 본문 없는 400이나 처리하지 않은 예외(500)로 내고, 첫 패스키 예외·잠금·활동 기록을 한 트랜잭션에 넣을 수 없으며, OpenAPI 계약([0014](0014-openapi-contract-and-web-types.md))에 나오지 않는다. 운영 API로 두면 오류 형식(400 `PASSKEY_INVALID`, 403 `MFA_REQUIRED`), 입력 검증, 계약 문서가 다른 API와 같다.
- 첫 패스키 예외: 패스키가 하나도 없으면 1단계 세션으로 등록할 수 있다. 처음 로그인한 운영자와 패스키를 초기화한 운영자(POL-AUTH-06 ②④)가 이 길을 쓴다. 패스키가 있으면 등록에도 2단계가 필요하다. 같은 운영자의 요청이 동시에 와도 함께 통과하지 않도록 패스키 사용자 행을 잠그고 센다.
- 등록 옵션은 서버 세션에 두고 한 번만 쓴다. 옵션의 사용자 이름이 지금 운영자와 다르면 거부한다.
- 목록 `GET /api/v1/admin/me/passkeys`, 해제 `DELETE /api/v1/admin/me/passkeys/{credentialId}`는 2단계가 필요하다. 남의 패스키는 404, 마지막 하나는 422 `LAST_PASSKEY_REQUIRED`(POL-AUTH-06 ①, NIST SP 800-63B-4가 권하는 "인증 수단 둘 이상"을 지키도록 해제로 0개를 만들지 않음). 등록·해제는 활동 기록(`passkey_register`, `passkey_delete`)에 남는다.
- Spring Security 기본값을 그대로 쓴다: 증명(attestation) 요청 없음, 검색 가능한 자격 증명 필수, 사용자 확인 선호, 옵션 유효 5분.

### 신뢰 당사자와 저장

- RP ID와 허용 출처는 `matfollow.login.passkey.rp-id`, `allowed-origins`다. 운영은 `matfollow.com`과 `https://www.matfollow.com`, 로컬은 `localhost`와 `http://localhost:3000`. 패스키는 RP ID에 묶이므로 Firebase 미리보기 주소(`*.web.app`)에서는 쓸 수 없다.
- 저장은 Spring Security 공식 JDBC 저장소(`auth.user_entities`, `auth.user_credentials`)다. 이 저장소는 표 이름에 스키마를 붙이지 않아, 연결의 검색 경로를 `public,auth`로 둔다(`spring.datasource.hikari.data-source-properties.currentSchema`). 앱 SQL은 지금처럼 스키마를 붙인다.
- 공식 표에는 패스키 사용자 이름의 고유 제약이 없어 동시에 두 번 만들면 한 운영자의 패스키가 둘로 갈린다. 고유 제약을 더한다(`V202612101600`).

### 시험

- 가짜 인증기(`FakePasskey`)가 서버가 쓰는 webauthn4j 자료형으로 "none" 증명과 ES256 서명을 만든다. 새 의존성 없이 실제 등록·인증 검증을 거친다.

## 결과

- 좋은 점:
  - 다요소 판단과 서명 검증은 Spring Security가 하고, 우리 코드는 경로·첫 패스키 예외·운영자 일치 확인만 더한다.
  - 다른 출처(피싱 사이트)에서 만든 등록·서명은 거부된다(WebAuthn의 출처 결합).
  - 패스키 오류가 다른 API와 같은 ProblemDetail로 나온다.
- 나쁜 점:
  - 패스키 인증 두 경로는 Spring Security 필터라 OpenAPI 문서에 나오지 않는다. API 명세서 9.1에 적는다.
  - Spring Security가 경로를 바꿀 수 있게 하거나 등록 필터의 오류 처리를 바꾸면, 직접 만든 연결을 다시 맞춰야 한다.
  - 패스키를 해제해도 그 패스키로 이미 올린 세션은 남는다. 세션 끊기는 해제 API와 함께 PR C에서 한다.

## 확인 방법

- `PasskeyTests`: 첫 패스키 등록(1단계), 패스키 인증으로 두 요소와 세션 번호 교체, 1단계 세션의 운영 API 403 `MFA_REQUIRED`, 두 번째 등록은 2단계 필요, 목록·해제와 마지막 하나 422, 남의 패스키 404, 다른 운영자의 패스키로 2단계 불가, 다른 출처의 등록·인증 거부, 옵션 없는 등록 거부, 이름 검증, 해제된 운영자의 두 요소 세션 끊김.
