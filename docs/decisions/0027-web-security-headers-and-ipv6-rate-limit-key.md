---
status: accepted
date: 2026-12-11
---

# 웹 보안 헤더는 Nuxt 경로 규칙으로, 요청 제한의 IPv6 키는 /64로

## 맥락과 문제

2026-12-11 전면 점검에서 두 빈틈을 찾았다. ① Nuxt가 내는 화면 응답에 보안 헤더가 하나도 없었다. 관리자 화면을 다른 사이트가 iframe에 넣어 누르게 하는 클릭재킹을 막을 수 없고, 브라우저의 형식 추측과 리퍼러 누출도 열려 있었다(OWASP HTTP Headers Cheat Sheet, OWASP Clickjacking Defense Cheat Sheet). ② 로그인 요청 제한(0026)은 IP 글자 그대로를 키로 써서, IPv6 가입자가 받는 /64 안에서 주소만 바꾸면 한도를 피할 수 있었다.

## 고려한 선택지

- 헤더: `nuxt-security` 모듈 / Nitro 경로 규칙(`routeRules` `headers`) / CloudFront 응답 헤더 정책
- IPv6 키: 주소 그대로 / /64로 묶기 / /48로 묶기

## 결정

- 헤더는 **Nuxt `routeRules['/**'].headers`**로 모든 응답에 붙인다(Nuxt 4 "Hybrid Rendering" 문서). 새 의존성이 없고, 로컬·E2E·EC2·CloudFront 어디서나 같은 헤더가 나온다. 값: `Content-Security-Policy: frame-ancestors 'none'; base-uri 'self'; object-src 'none'; form-action 'self'`, `X-Frame-Options: DENY`(옛 브라우저용), `X-Content-Type-Options: nosniff`, `Referrer-Policy: strict-origin-when-cross-origin`, `Permissions-Policy: geolocation=(self), camera=(), …`(내 위치는 같은 출처만, FR-MAP-02). 스크립트 출처를 막는 CSP(`script-src`)는 Nuxt가 인라인 페이로드를 쓰므로 nonce가 필요해 이번에는 걸지 않는다. HSTS는 HTTPS를 끝내는 CloudFront의 응답 헤더 정책에서 붙인다(배포 가이드).
- IPv6 키는 **앞 64비트(/64)**로 묶는다(`ClientIpResolver.rateLimitKey`). 가입자 한 명에게 /64를 주는 것이 표준 권고(RFC 6177)이고, /48로 묶으면 같은 회사·통신사 사용자가 함께 막힐 수 있다. IPv4는 그대로다.

### 결과

- 좋은 점: 클릭재킹·형식 추측·리퍼러 누출을 막고, IPv6로 요청 제한을 피하는 길을 닫았다. 문의 접수의 IP별 제한(FR-INQ-03)도 같은 키를 쓴다.
- 나쁜 점: 스크립트 CSP는 아직 없다. 공개 화면을 만든 뒤 nonce 방식으로 다시 본다(제품 백로그 IDEA-058).

### 확인 방법

- `web/e2e/admin-login.spec.ts`의 "화면 응답에 보안 헤더가 붙는다".
- `ClientIpResolverTests`의 `rateLimitKey…` 시험.
