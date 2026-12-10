---
status: accepted
date: 2026-12-10
---

# 관리자 로그인 화면: 브라우저 전용 화면, Nitro 프록시, 계약에서 만든 타입, 가상 인증기 E2E

## 맥락과 문제

M4 PR D에서 운영자가 실제 화면으로 로그인하게 해야 했다(FR-AUTH-01·02, 화면 설계서 ADM-00, 흐름 F-10). 정할 것은 다섯 가지였다. 관리자 화면을 서버에서 그릴지, 브라우저의 `/api` 요청을 Spring으로 어떻게 넘길지, 화면이 첫 패스키 등록과 패스키 인증 중 어디로 갈지 무엇으로 고를지, API 타입을 어떻게 맞출지, 소셜 로그인과 패스키를 거치는 흐름을 어떻게 자동으로 시험할지다. 기준 문서는 Nuxt 4 `routeRules`, h3 `proxyRequest`, WebAuthn Level 3(`PublicKeyCredential.parseCreationOptionsFromJSON`·`toJSON`), openapi-typescript, Playwright `webServer`, Chrome DevTools Protocol `WebAuthn` 도메인이다.

## 결정

- **관리자 화면은 브라우저에서만 그린다**(`routeRules: { '/admin/**': { ssr: false } }`). 관리자 화면은 검색 노출이 필요 없고 로그인한 운영자만 쓴다. 서버 렌더링을 하면 Nitro가 운영자의 세션 쿠키를 받아 Spring에 넘겨야 하는데, 브라우저 전용이면 쿠키는 브라우저와 Spring 사이에서만 오간다. 권한은 Spring이 요청마다 확인하고(0021), 화면의 전역 미들웨어는 갈 화면만 고른다.
- **`/api/**`는 Nitro 서버 경로 하나가 Spring으로 그대로 넘긴다**(`server/routes/api/[...path].ts`, `proxyRequest`). 대상은 실행 설정 `NUXT_API_BASE`(기본 `http://127.0.0.1:8081/api`)다. h3의 `proxyRequest`는 기본으로 리다이렉트를 서버에서 따라가므로 `fetchOptions: { redirect: 'manual' }`로 302를 브라우저에 그대로 돌려준다. 그러지 않으면 소셜 로그인 시작(302 → 공급자)의 화면이 우리 주소로 보이고 로그인이 깨진다(E2E에서 확인).
- **`GET /api/v1/admin/me`에 `hasPasskey`를 더한다**(더하기만 하는 바뀜, 계약 검사 통과). 1단계 세션은 패스키 목록을 받을 수 있지만, 화면이 갈 곳을 고르는 데 필요한 것은 "하나라도 있는가"뿐이라 한 번의 요청으로 끝낸다. `factors`에 `passkey`가 있으면 첫 화면, 없고 `hasPasskey`면 `/admin/login/passkey`, 둘 다 없으면 `/admin/passkeys`(첫 패스키 만들기)다.
- **쓰기마다 CSRF 토큰을 새로 받는다**(`GET /api/v1/csrf`). 로그인·패스키 인증·초대 확인이 세션 번호와 함께 토큰을 바꾸므로(0020), 토큰을 화면에 들고 있으면 낡는다. 요청 하나가 더 들지만 관리자 화면의 쓰기는 드물다.
- **패스키는 WebAuthn Level 3의 JSON 도우미만 쓴다**. 서버가 표준 JSON을 주고받으므로(0020) `@simplewebauthn/browser` 같은 라이브러리 없이 `parse…FromJSON`과 `credential.toJSON()`으로 된다. 이 도우미가 없는 브라우저에는 "패스키를 지원하는 브라우저에서 열어 주세요"를 보인다(ADM-00).
- **초대 토큰은 주소의 조각(`#`)에서 읽고 바로 지운다**(`history.replaceState`, 0022). 형식(base64url 43자)이 다르면 서버에 묻지 않고 "링크가 잘렸어요"를 보인다.
- **로그인 뒤 돌아갈 주소**는 `/admin` 아래의 경로만 받는다(`//`, `\` 거부, 열린 리다이렉트 방지). 소셜 로그인이 다른 사이트를 거치므로 탭 안의 `sessionStorage`에 잠시 둔다.
- **API 타입은 계약 문서에서 만든다**(`npm run api:types`, openapi-typescript → `app/types/api.d.ts`). 만든 파일을 커밋하고, CI의 웹 작업이 다시 만들어 차이가 없는지 본다(0014의 "웹 타입" 단계).
- **E2E는 Playwright로 실제 API와 함께 돈다**. `webServer`가 시험용 API(`spring-boot:test-run`: 빈 PostGIS 컨테이너, 가짜 OIDC 공급자, 로컬 소유자 `local-owner`)와 Nuxt 개발 서버를 띄운다. 가짜 공급자에는 사용자 번호를 넣는 `/authorize` 화면을 더했다(시험 코드에만 있음). 패스키는 CDP의 가상 인증기(`WebAuthn.addVirtualAuthenticator`)로 만든다. 화면 사진은 휴대폰(390×844)과 데스크톱(1280×800) 두 크기로 남기고 CI 산출물로 올린다.

## 검토한 다른 안

- **관리자 화면도 서버에서 그리기**: 첫 화면이 조금 빨라지지만 Nitro가 세션 쿠키를 다뤄야 하고, 관리자 화면에서 얻는 것이 없다.
- **`nitro.routeRules`의 `proxy`로 넘기기**: 설정 한 줄이지만 대상 주소가 빌드 때 굳어 `NUXT_API_BASE`로 바꿀 수 없다.
- **화면이 `GET /admin/me/passkeys`로 갈 곳을 고르기**: 바뀐 API가 없지만 로그인 단계마다 요청이 하나 더 든다. 목록은 첫 화면의 "패스키 하나뿐" 안내(POL-AUTH-06 ①)에만 쓴다.
- **E2E에서 패스키 단계를 API로 건너뛰기**: 빠르지만 실제 브라우저의 WebAuthn 호출과 프록시의 쿠키·리다이렉트 처리를 시험하지 못한다. 프록시가 리다이렉트를 따라가던 문제도 E2E가 찾았다.

## 결과

- 좋은 점: 새 런타임 의존성 없이 로그인 흐름 전체가 CI에서 실제 브라우저로 검증된다. 계약과 웹 타입이 어긋나면 CI가 막는다.
- 나쁜 점: E2E 작업이 API를 띄우느라 몇 분 걸린다. 가상 인증기는 Chromium에서만 되므로 Safari·실제 휴대폰은 오픈 전 실제 기기 확인(TC-COMPAT)으로 한다. 화면의 5회 실패 제한은 안내일 뿐이고, 서버 쪽 시도 제한은 TC-AUTH-012에서 한다.
