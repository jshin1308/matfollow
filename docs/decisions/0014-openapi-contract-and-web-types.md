---
status: accepted
date: 2026-12-10
---

# API 계약: 코드에서 만든 OpenAPI 3.1 문서를 커밋하고 CI가 깨지는 변경을 막는다

## 맥락과 문제

API 명세서(`docs/design/api-specification.md` 0장)는 API 계약의 원본을 "코드에서 생성해 저장소에 커밋하는 OpenAPI 3.1 문서"로 정하고, 생성 도구·파일 위치·웹 타입 생성 도구를 M3 PR C에서 확정하기로 했다. 화면(Nuxt)과 API(Spring)가 같은 계약을 보고, 기존 화면을 깨는 변경이 모르게 들어가지 않아야 한다.

## 고려한 선택지

- 문서 생성: springdoc-openapi 3.x(코드에서 생성) / 손으로 쓴 YAML을 원본으로(코드 생성) / 문서 없이 시험만
- 깨지는 변경 검사: oasdiff / openapi-diff(Java) / 검사 없음
- 웹 타입: openapi-typescript / @hey-api/openapi-ts / orval / 손으로 쓴 타입

## 결정

**생성**: springdoc-openapi 3.2.1(`springdoc-openapi-starter-webmvc-api`, Spring Boot 4용 3.x 계열)로 `/v3/api-docs`에서 OpenAPI 3.1 문서를 만든다. 이유: 컨트롤러·record·Bean Validation이 원본이라 코드와 문서가 어긋날 수 없고, Spring Boot 4 공식 호환 버전이 있다.

- 화면용 UI(Swagger UI)는 넣지 않는다. 배포 프로필(`prod`)은 `springdoc.api-docs.enabled: false`로 문서 경로를 열지 않는다.
- 공통 부분은 `OpenApiConfiguration`이 채운다(API 명세서 12장): 문서 정보, 서버 `https://www.matfollow.com`, 오류 형식 `Problem`, 모든 동작의 `default` 응답(`application/problem+json`), 모듈 이름 태그(`place`·`content`·`operation`).
- 경로는 `/api/v1/…` 그대로 나온다. 이를 위해 매핑 버전을 `ApiVersions.V1 = "v1"`로 적는다(Spring은 `v1`과 `1`을 같은 버전으로 읽는다).
- null: JSpecify `@Nullable`을 `type: [..., "null"]`로 적고(`java-nullable-property-customizer`), 응답 스키마의 모든 속성은 required로 적는다. 응답은 값이 없어도 필드를 빼지 않기 때문이다(API 명세서 4.1). `Problem`은 Spring이 빈 필드를 빼므로 `type`, `title`, `status`, `code`만 required다.
- 응답 형식은 `application/json`, 키 정렬과 들여쓰기로 커밋 차이를 작게 한다.

**커밋 위치와 갱신**: `api/openapi/openapi.json`. `OpenApiDocumentTests`가 만든 문서와 커밋한 문서를 비교하므로, API를 바꾸고 문서를 갱신하지 않으면 `./mvnw verify`가 실패한다. 갱신 명령은 `./mvnw -pl api test -Dtest=OpenApiDocumentTests -Dopenapi.update=true`.

**스키마 이름**: springdoc은 스키마 이름을 레코드의 짧은 이름으로 짓는다. 두 컨트롤러가 같은 이름의 레코드를 쓰면 한쪽이 다른 쪽을 덮어 계약과 웹 타입이 틀어지므로(2026-12-11 공개 `Media`·`Person`·`Place`가 관리자 것으로 적힌 일), 웹 계층 레코드 이름은 겹치지 않게 짓고 `SchemaNameUniquenessTests`가 확인한다.

**한 번의 예외**: 위 일을 바로잡으면 계약에 적힌(실제 응답과 다른) 스키마가 바뀌어 oasdiff가 66건을 깨지는 변경으로 본다. 화면은 아직 이 공개 API를 쓰지 않아 실제로 깨지는 사용처가 없으므로, 사용자 결정(2026-12-11)으로 oasdiff의 공식 예외 기능(`--err-ignore`)에 그 66건만 적은 `api/openapi/breaking-ignore.txt`를 두고 CI가 파일이 있을 때만 읽게 했다. 목록 밖의 깨지는 변경은 그대로 막힌다. 이 파일과 CI의 예외 읽기는 바로 다음 PR(M11)에서 지웠다.

**깨지는 변경 검사**: CI의 "API 계약 검사(oasdiff)" 작업이 PR의 문서와 기준 브랜치의 문서를 `oasdiff breaking --fail-on ERR`로 비교한다. 필드·경로 삭제, 타입 변경, 필수 요청 필드 추가처럼 기존 화면을 깨는 변경은 PR이 막힌다. 바뀐 점 목록(`oasdiff changelog`)도 로그에 남긴다. oasdiff는 1.42.0 바이너리를 SHA-256으로 확인해 받는다(gitleaks와 같은 방식). 깨지는 변경이 꼭 필요하면 명세서 2장대로 `/v2`를 만든다.

**웹 타입**: openapi-typescript로 `api/openapi/openapi.json`에서 `web/app/types/api.d.ts`를 만든다. 이유: 런타임 코드 없이 타입만 만들어 Nuxt의 `$fetch`·`useFetch`와 함께 쓸 수 있고, 생성 결과가 OpenAPI 3.1의 null 표기를 정확히 옮긴다(`string | null`).

- 화면이 처음 API를 부르는 PR(M4 운영자 로그인)에서 설치한다. 지금은 화면에 쓸 곳이 없어 의존성만 늘기 때문이다.
- openapi-typescript 7.13.0의 peer 의존성은 `typescript ^5.x`이고 웹은 TypeScript 6을 쓴다. 설치할 때 `package.json`의 `overrides`로 웹의 TypeScript를 쓰게 한다. 이번 PR에서 임시 폴더에 TypeScript 6.0.3과 함께 설치해 지금 문서로 타입을 만들고 `tsc --strict`가 통과하는 것을 확인했다.
- 그 PR에서 `npm run api:types` 스크립트와, 생성 결과가 커밋본과 같은지 보는 CI 검사를 함께 더한다.

### 결과

- 좋은 점: API 계약이 PR 차이로 보이고, 깨지는 변경은 리뷰 전에 CI가 막는다. 화면 타입이 계약에서 바로 나온다.
- 나쁜 점: API를 바꿀 때마다 문서 갱신 명령을 한 번 더 돌려야 한다. springdoc 업그레이드로 문서 모양만 바뀌어도 커밋본을 갱신해야 한다.

### 확인 방법

- `OpenApiDocumentTests`(커밋본과 같음, 명세서 골격, 모든 동작의 오류 응답)가 CI에서 돈다.
- 이 PR에서 일부러 응답 필드를 지운 커밋을 올려 oasdiff 작업이 실패하는 것을 확인하고 되돌린다.
