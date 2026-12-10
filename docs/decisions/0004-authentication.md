---
status: accepted
date: 2026-12-10
---

# 로그인은 Spring Security가 직접 한다

## 맥락과 문제

회원 번호를 로그인 업체에 묶지 않고, 사용자 수 요금 없이 카카오·네이버·Google·Apple 로그인을 붙여야 한다. Phase 1은 운영자 로그인만 연다.

## 고려한 선택지

- Spring Security 7(OAuth2 Client, Spring Session JDBC, WebAuthn)
- Supabase Auth 같은 외부 인증 서비스

## 결정

고른 것: "Spring Security 7". 이유: 네 곳 모두 표준 OAuth2로 붙고 업체 종속과 사용자 수 요금이 없다.

- 회원 번호는 우리가 만든 `users.id`(무작위 uuid)이고, 소셜 계정은 `user_identities`로 잇는다.
- Phase 1은 운영자만: 카카오·Google 로그인 + 패스키(WebAuthn) 2단계 인증. 처음 보는 계정은 거부한다.
- 서버 세션(Spring Session JDBC), 쿠키 이름 `__session`(Firebase Hosting이 이 이름의 쿠키만 넘긴다), HttpOnly·Secure·SameSite=Lax.

### 결과

- 좋은 점: 로그인 업체를 바꿔도 회원 번호가 그대로다.
- 나쁜 점: 패스키 + OAuth2 다요소 인증은 Spring Security 7의 새 기능이라 예제가 적다(개발 1단계 M4에서 가장 길게 잡음).

### 확인 방법

- M4의 권한 시험표(모든 API × 4가지 사용자)가 CI에서 돈다.
