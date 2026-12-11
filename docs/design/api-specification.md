# API 명세서

| 항목 | 내용 |
| --- | --- |
| 문서 | API 명세서(API Specification, OpenAPI 3.1) |
| 따르는 표준 | OpenAPI Specification 3.1(문서 구조), RFC 9457(오류), RFC 9110(HTTP 의미), Google AIP(표준이 없는 항목) |
| 대상 | Phase 1의 공개 API, 로그인 없는 쓰기 API, 운영 API(`/api/v1/admin/**`) |
| 기준 | 설계 문서 "API 규약", 개발 1단계 계획 M3·M4, 결정 기록 [0004](../decisions/0004-authentication.md)·[0005](../decisions/0005-hosting-on-aws.md)·[0013](../decisions/0013-api-conventions-and-errors.md)·[0014](../decisions/0014-openapi-contract-and-web-types.md)·[0019](../decisions/0019-operator-login-and-session.md)·[0020](../decisions/0020-passkey-second-factor.md)·[0021](../decisions/0021-operator-permission-checks.md) |
| 작성일 | 2026-12-10 |

## 0. 이 문서와 OpenAPI 문서의 관계

API 계약의 최종 원본은 Spring 코드에서 생성해 저장소에 커밋하는 **OpenAPI 3.1 문서** [`api/openapi/openapi.json`](../../api/openapi/openapi.json)이다([0014](../decisions/0014-openapi-contract-and-web-types.md)).

| 항목 | 정한 값 |
| --- | --- |
| 생성 도구 | springdoc-openapi 3.2.1(`springdoc-openapi-starter-webmvc-api`). 화면용 UI(Swagger UI)는 넣지 않는다 |
| 문서 경로 | `/v3/api-docs`는 로컬·시험에서만 연다. 배포 프로필(`prod`)은 `springdoc.api-docs.enabled: false` |
| 커밋본 갱신 | `OpenApiDocumentTests`가 생성 결과와 커밋본을 비교한다. API를 바꾸면 `./mvnw -pl api test -Dtest=OpenApiDocumentTests -Dopenapi.update=true`로 갱신한다 |
| 깨지는 변경 검사 | CI의 "API 계약 검사(oasdiff)" 작업이 기준 브랜치의 문서와 `oasdiff breaking --fail-on ERR`로 비교해 막는다. 꼭 필요하면 2장대로 `/v2`를 만든다 |
| 웹 타입 | openapi-typescript로 `web/app/types/api.d.ts`를 만든다. 화면이 처음 API를 부르는 M4에서 설치한다(TypeScript 6과 맞추려고 npm `overrides`를 쓴다) |

이 문서는 그 원본이 생기기 전과 생긴 뒤에 하는 일이 다르다.

| 시점 | 이 문서의 역할 |
| --- | --- |
| 지금(M3 이전) | 엔드포인트 목록, 공통 규약, 오류 코드, 권한 이름의 **설계 기준**. 구현은 이 문서를 보고 만든다 |
| OpenAPI 문서가 생긴 뒤 | 요청·응답 필드의 원본은 OpenAPI 문서. 이 문서는 공통 규약(1~7장)과 엔드포인트 색인·권한 표(8~10장)만 유지하고, 필드 수준 설명은 OpenAPI 문서를 가리킨다 |

둘이 어긋나면 OpenAPI 문서(곧 코드)가 맞고, 이 문서를 같은 PR에서 고친다. 공통 규약(경로 버전, ProblemDetail 오류, 검증)은 M3에서 코드로 들어갔다([0013](../decisions/0013-api-conventions-and-errors.md)). 8~10장의 엔드포인트 중 아직 구현되지 않은 것은 설계 기준이고, 구현되면 OpenAPI 문서가 원본이 된다.

## 1. 기본 사항

| 항목 | 값 |
| --- | --- |
| 기본 주소 | `https://www.matfollow.com/api` (같은 출처. 하위 도메인 `api.`는 쓰지 않음) |
| 버전 | 1.0 |
| 형식 | 요청·응답 `application/json; charset=utf-8`. 지도 핀은 `application/geo+json`, 오류는 `application/problem+json` |
| 인증 | 서버 세션 쿠키 `__session`(HttpOnly·Secure·SameSite=Lax). Phase 1은 운영자만 로그인 |
| CSRF | 세션이 있는 상태 변경 요청은 `X-XSRF-TOKEN` 헤더 필수 |
| 문자 | UTF-8. 이름 칸은 서버가 저장 전에 유니코드 NFC로 바꿈 |
| 시각 | RFC 3339 UTC(`2026-12-10T03:00:00Z`). 날짜만 있는 값은 `2026-12-10`. 화면이 서울 시간으로 바꿈 |
| 좌표 | RFC 7946 GeoJSON, 순서는 **경도, 위도**(WGS84) |

브라우저는 같은 출처의 `/api`를 부르고, Nuxt가 Nitro `routeRules` 프록시로 같은 인스턴스의 Spring(`127.0.0.1:8081`)에 넘긴다. 서버 렌더링 중인 Nuxt는 Spring을 `http://127.0.0.1:8081/api`로 바로 부르며 받은 `__session` 쿠키와 `traceparent`를 넘긴다([아키텍처 설계서](architecture-description.md) 4장).

## 2. 버전 정책

- 버전은 Spring Framework 7의 API 버전 기능으로 경로 조각에서 읽는다([Spring MVC API Versioning](https://docs.spring.io/spring-framework/reference/web/webmvc-versioning.html)). 경로 조각 방식은 버전이 없는 경로를 오류로 처리하므로, 버전이 없는 경로(로그인 공식 경로 등)는 경로 판정 조건으로 제외한다. 지원하지 않는 버전(`/api/v2/…`)은 400 `UNSUPPORTED_API_VERSION`, 버전이 없는 업무 경로(`/api/…`)는 404 `NOT_FOUND`다([0013](../decisions/0013-api-conventions-and-errors.md)).
- 필드를 더하는 것처럼 기존 화면을 깨지 않는 변경은 같은 버전에서 한다. 필드를 빼거나 뜻을 바꾸는 변경만 `/v2`를 만들고, 옛 버전은 앱 사용자가 옮겨 갈 때까지 둔다.
- 없앨 버전에는 RFC 9745 `Deprecation`과 RFC 8594 `Sunset` 헤더를 붙인다(Spring의 `ApiVersionDeprecationHandler` 기본 구현).
- 클라이언트는 모르는 필드를 무시해야 한다. 서버는 응답에 필드를 언제든 더할 수 있다.

## 3. 자원과 주소

### 3.1 이름

- 자원 이름은 복수형 소문자, 여러 단어는 하이픈(`/site-settings`, `/intake-items`).
- JSON 필드는 camelCase. 열거 값은 DB 값과 같은 소문자 snake_case 문자열(`"published"`, `"ranking_excluded"`).
- 표준 동작(목록·조회·만들기·고치기·지우기)은 HTTP 메서드로, 상태를 바꾸는 업무 동작은 AIP-136 사용자 정의 메서드 형식 `POST /자원/{id}:동작`으로 쓴다(예: `POST /admin/visits/{id}:publish`). 상태 칸을 `PATCH`로 직접 바꾸게 하지 않는 이유는, 공개처럼 검사·기록·부수 효과가 따르는 동작을 한곳에서 지키기 위해서다.

### 3.2 메서드 의미

| 메서드 | 쓰임 | 성공 응답 |
| --- | --- | --- |
| `GET` | 조회. 안전하고 캐시할 수 있음 | 200 |
| `POST` | 만들기 | 201 + `Location` 헤더 + 만든 자원 |
| `POST …:동작` | 업무 동작 | 200 + 바뀐 자원 |
| `PATCH` | 일부 고치기(JSON Merge Patch, RFC 7396). 운영 API만 | 200 + 고친 자원 |
| `PUT` | 하위 목록 통째로 바꾸기(영업시간, 메뉴, 출연자) | 200 + 바뀐 목록 |
| `DELETE` | 삭제 표시(`deleted_at`). 운영 API만 | 204 |

### 3.3 식별자

- **공개 API는 `public_id`만 쓴다**(소문자·숫자 10자, `^[a-z0-9]{10}$`). 가게·콘텐츠·출연자가 해당한다. 내부 번호(bigint)는 응답에 넣지 않는다. 내부 번호가 밖에 나가면 규모가 드러나고 번호를 차례로 넣어 보는 공격에 쓰이기 때문이다.
- **운영 API는 `public_id`가 없는 표에 한해 내부 번호를 쓴다.** 근거(`visits`), 문의(`inquiries`), 대기열(`intake_queue`), 노출 조치(`place_restrictions`) 등은 공개 주소가 없어 `public_id`를 두지 않았다. 운영 API는 2단계 인증과 권한 확인을 거친 운영자만 부르고 모든 접근이 활동 기록에 남으므로, 위 위험이 생기지 않는다. 이 규칙은 설계 문서의 "주소의 식별자는 `public_id`만"을 좁힌 것이다([0017](../decisions/0017-admin-ids-uptime-target-and-deploy-migrations.md), [데이터베이스 설계서](database-design.md) 12장 제안 9).
- 코드 표는 코드가 식별자다(`/admin/roles/{code}`, `/admin/platforms/{code}`).
- 운영 API의 내부 번호는 JSON에서 문자열로 준다(`"id": "1024"`). JavaScript 숫자 정밀도(2^53) 문제를 피하고, 나중에 형식을 바꿔도 화면이 깨지지 않게 한다(AIP-122 권고).

## 4. 요청과 응답 형식

### 4.1 성공 응답

- 감싸지 않는다(`{ "data": … }` 없음). 자원 하나는 객체, 목록은 4.2의 목록 형식이다.
- 값이 없으면 필드를 빼지 않고 `null`로 준다. OpenAPI 문서에 null 가능 여부(`type: [string, "null"]`)를 적는다.
- 모든 자원 응답은 서버가 정한 필드만 준다. DB 행을 그대로 직렬화하지 않고 응답 record로 옮긴다.

### 4.2 목록과 쪽 나누기(AIP-158)

요청:

| 매개변수 | 설명 |
| --- | --- |
| `pageSize` | 기본 20, 최대 100. 더 크면 100으로 맞춤. 음수는 400 |
| `pageToken` | 이전 응답의 `nextPageToken`. 다른 매개변수는 첫 요청과 같아야 하고, 다르면 400 `INVALID_PAGE_TOKEN` |
| `orderBy` | AIP-132. 예: `orderBy=createdAt desc`. API마다 허용 필드를 정하고 그 밖은 400 |
| `filter` | AIP-160의 부분 집합. API마다 허용 필드·연산자를 정하고 그 밖은 400 |

응답:

```json
{
  "items": [],
  "nextPageToken": "",
  "totalSize": 0
}
```

- `nextPageToken`이 빈 문자열이면 마지막 쪽이다.
- 토큰은 서버만 읽는 값이다(정렬 키와 마지막 행의 키를 담아 서명). 오프셋을 쓰지 않으므로 새 행이 끼어도 중복·누락이 없다(키셋 쪽 나누기).
- `totalSize`는 관리자 표처럼 전체 건수가 필요한 API에만 둔다. 공개 목록은 세지 않는다.
- `orderBy`·`filter` 값은 SQL에 그대로 넣지 않는다. 서버가 정해 둔 목록에서 고른 열 이름만 MyBatis에 넘긴다([0003](../decisions/0003-database-and-data-access.md)의 `${}` 금지).

### 4.3 캐시와 조건부 요청

| 응답 | 헤더 |
| --- | --- |
| 공개 읽기(가게·영상·출연자·지역·지도 핀·사이트 설정·사이트 문서) | `Cache-Control: max-age=0, public, s-maxage=300`(Spring이 쓰는 순서) + `ETag`(응답 JSON의 SHA-256, 강한 ETag) |
| 로그인 사용자의 응답, 운영 API, 쓰기 응답 | `Cache-Control: private, no-store` |
| 오류 응답 | `Cache-Control: no-store` |

공개 읽기 응답은 쿠키를 만들지 않는다(`Set-Cookie` 없음). 세션 쿠키가 생기면 CDN 캐시를 함께 쓸 수 없다.

## 5. 동시 수정(낙관적 잠금)

관리자 수정은 RFC 9110의 조건부 요청으로 막는다.

1. `GET`이 자원과 함께 `ETag: "…"`를 준다.
2. `PATCH`·`PUT`·`DELETE`·업무 동작은 `If-Match: "…"`를 보낸다.
3. 그사이 다른 운영자가 고쳤으면 412 `PRECONDITION_FAILED`. 화면은 다시 읽게 한다.
4. `If-Match` 없이 보내면 428 `PRECONDITION_REQUIRED`(RFC 6585).

규칙:

- **ETag는 강한 검증자(strong validator)**다. RFC 9110의 `If-Match`는 강한 비교만 하므로 약한 ETag(`W/"…"`)는 절대 일치하지 않는다.
- 수정용 ETag 값은 자원의 기준 행(aggregate root) `updated_at`과 번호로 만든 해시다. 목록 항목에는 `etag` 필드로 준다(AIP-154). 관리자 해제부터 쓴다([0021](../decisions/0021-operator-permission-checks.md), M4 PR C1 구현. 공개 읽기의 ETag는 4.3처럼 응답 본문 해시). 가게의 영업시간·링크·별칭처럼 딸린 행을 고치면 서비스가 기준 행(`places`)의 `updated_by`를 함께 갱신해 `updated_at`이 바뀌게 한다([상세 설계서](software-design-description.md) F-17).
- 공개 읽기의 `ETag`는 `If-None-Match` → 304에 쓴다.

## 6. 오류

### 6.1 형식(RFC 9457 ProblemDetail)

모든 오류는 `application/problem+json`이다. Spring의 `ProblemDetail`을 우리 `ResponseEntityExceptionHandler`가 만든다. 직접 만든 처리기가 있으면 `spring.mvc.problemdetails.enabled` 속성은 효과가 없으므로 켜지 않는다. 오류 코드의 원본은 코드의 `ProblemCode` 열거형이고(`com.matfollow.shared.error`), 이 장의 표는 그것을 옮긴 것이다([0013](../decisions/0013-api-conventions-and-errors.md)).

```json
{
  "type": "https://www.matfollow.com/problems/validation-failed",
  "title": "입력 값이 올바르지 않습니다",
  "status": 400,
  "detail": "입력 값 2개가 올바르지 않습니다.",
  "instance": "/api/v1/inquiries",
  "code": "VALIDATION_FAILED",
  "traceId": "4bf92f3577b34da6a3ce929d0e0e4736",
  "errors": [
    { "field": "body", "code": "SIZE" },
    { "field": "replyEmail", "code": "EMAIL" }
  ]
}
```

| 필드 | 설명 |
| --- | --- |
| `type` | `https://www.matfollow.com/problems/<코드를 소문자-하이픈으로>`(예: `validation-failed`). 문서 페이지가 없어도 식별자로 씀 |
| `title`, `detail` | `title`은 코드별 한국어 고정 문구, `detail`은 상황 설명(Spring 기본 오류는 영어 문장이 그대로 나갈 수 있음). 개발·로그용이고 **화면 문구는 화면이 `code`로 고른다** |
| `status` | HTTP 상태 코드와 같음 |
| `instance` | 요청 경로 |
| `code` | 우리 확장. 대문자 snake_case, 화면과 시험이 의존하는 안정된 값 |
| `traceId` | W3C Trace Context의 추적 번호. 같은 값이 로그에 있음 |
| `errors` | 400 입력 오류일 때만. `field`는 요청 JSON의 경로(`menus[0].name`), `code`는 검증 종류(`REQUIRED`, `SIZE`, `PATTERN`, `EMAIL`, `RANGE`. 그 밖은 Bean Validation 애너테이션 이름을 대문자 snake_case로 바꾼 값). 빠진 필수 쿼리 매개변수도 여기에 `REQUIRED`로 들어감 |

응답에 예외 이름·스택·SQL·내부 번호를 넣지 않는다.

### 6.2 상태 코드와 공통 오류 코드

| 상태 | `code` | 언제 |
| --- | --- | --- |
| 400 | `VALIDATION_FAILED` | Bean Validation 실패(`errors` 포함) |
| 400 | `MALFORMED_REQUEST` | JSON 문법 오류, 형식이 틀린 매개변수 값 |
| 400 | `UNSUPPORTED_API_VERSION` | 지원하지 않는 API 버전(`/api/v2/…`) |
| 400 | `INVALID_PAGE_TOKEN` | 토큰 위조·만료·매개변수 불일치 |
| 401 | `AUTHENTICATION_REQUIRED` | 로그인이 필요한 API를 세션 없이 부름 |
| 403 | `MFA_REQUIRED` | 패스키 요소가 없는 세션으로 운영 API를 부름 |
| 403 | `PERMISSION_DENIED` | 권한(`자원.동작`)이 없음 |
| 403 | `CSRF_INVALID` | CSRF 토큰 없음·불일치, 출처 확인 실패 |
| 404 | `NOT_FOUND` | 없음. 숨김 조치·삭제 표시·비공개 자원도 공개 API에서는 404 |
| 405 | `METHOD_NOT_ALLOWED` | 지원하지 않는 메서드 |
| 406 | `NOT_ACCEPTABLE` | `Accept`에 맞는 응답 형식이 없음 |
| 409 | `ALREADY_EXISTS` | 고유 제약 위반(구체 코드가 없을 때) |
| 409 | `STATE_CONFLICT` | 지금 상태에서 할 수 없는 동작(구체 코드가 없을 때) |
| 412 | `PRECONDITION_FAILED` | `If-Match` 불일치(다른 사람이 먼저 고침) |
| 413 | `PAYLOAD_TOO_LARGE` | 요청 본문이 한도를 넘음 |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | JSON이 아닌 본문 |
| 422 | `BUSINESS_RULE_VIOLATION` | 업무 규칙 위반(구체 코드가 없을 때) |
| 428 | `PRECONDITION_REQUIRED` | 수정 요청에 `If-Match` 없음 |
| 429 | `RATE_LIMITED` | 요청 제한. `Retry-After` 헤더(초) |
| 500 | `INTERNAL` | 서버 오류. `traceId`로 로그를 찾음 |
| 503 | `MAINTENANCE` | 점검 모드의 쓰기 요청. `Retry-After` |
| 503 | `UNAVAILABLE` | DB 연결 대기 초과, 외부 장애 |

409와 422의 구분: 409는 다른 데이터와 부딪힘(중복, 이미 다른 사람이 잡은 대기열), 422는 요청 자체는 올바르지만 업무 규칙이 허락하지 않음(체크리스트를 채우지 않은 공개, 마지막 소유자 해제)이다.

### 6.3 업무 오류 코드(Phase 1)

| 상태 | `code` | 언제 | 관련 규칙 |
| --- | --- | --- | --- |
| 400 | `UNSUPPORTED_URL` | 해석할 수 없는 콘텐츠 주소(지원하지 않는 플랫폼·형식) | F-01 |
| 409 | `MEDIA_ALREADY_EXISTS` | 같은 플랫폼·외부 번호의 콘텐츠가 있음. `existing.publicId`를 함께 줌 | F-01, DB 12장 제안 4 |
| 409 | `INTAKE_ALREADY_CLAIMED` | 다른 운영자가 입력 중(30분 안) | F-02 |
| 409 | `VISIT_ALREADY_LINKED` | 같은 콘텐츠에 같은 가게가 이미 연결됨 | F-03 |
| 422 | `PUBLISH_CHECKLIST_INCOMPLETE` | 공개 체크리스트 미완료 | F-03 |
| 422 | `PLACE_NOT_PUBLISHABLE` | 좌표가 없거나 삭제 표시된 가게에 근거 공개 | F-03, F-04 |
| 409 | `LICENSE_ALREADY_LINKED` | 인허가 관리번호가 이미 다른 가게에 연결됨 | F-04 |
| 422 | `RESTRICTION_PERIOD_INVALID` | 기간 숨김 90일 초과, 무기한 숨김에 예외 사유 없음 | F-06 |
| 422 | `PRIVACY_NOT_VERIFIED` | 본인 확인 전 개인정보 요청을 처리 완료로 바꿈 | F-12 |
| 400 | `VERIFICATION_TOKEN_INVALID` | 개인정보 요청 확인 링크가 틀렸거나 만료됨 | F-12 |
| 422 | `EXPORT_REASON_REQUIRED` | 사유 없는 내보내기 | F-16 |
| 422 | `LAST_OWNER_REQUIRED` | 마지막 소유자를 해제하거나 역할을 바꿈 | F-15 |
| 422 | `SYSTEM_ROLE_IMMUTABLE` | 기본 역할(`owner`·`operator`)을 지우거나 소유자의 권한을 바꿈 | F-15 |
| 400 | `UNKNOWN_PERMISSION` | 코드에 없는 권한 이름 | F-15 |
| 422 | `FORBIDDEN_PHRASE` | 운영자가 쓴 화면 문구(요약 등)에 금지 표현 | F-19 |
| 422 | `TEMPLATE_PUBLISHED` | 게시한 판(약관·메일 템플릿)을 고치려 함. 새 판을 만들어야 함 | F-22 |
| 400 | `PASSKEY_INVALID` | 패스키 등록 응답을 확인하지 못함(옵션 없음·만료, 출처·챌린지 불일치, 형식 오류, 이미 등록됨) | F-14 |
| 401 | `PASSKEY_REJECTED` | 패스키 인증 실패(서명·출처 불일치, 다른 운영자의 패스키, 해제된 운영자) | F-14 |
| 422 | `LAST_PASSKEY_REQUIRED` | 마지막 패스키를 해제하려 함 | F-14, POL-AUTH-06 |
| 400 | `INVITATION_INVALID` | 운영자 초대 토큰이 틀렸거나, 이미 쓰였거나, 취소·만료됨(어느 쪽인지 알리지 않음) | F-15, [0022](../decisions/0022-operator-invitation-links.md) |

DB 제약 위반은 서버가 제약 이름으로 위 코드에 맞춰 바꾼다. 예상하지 못한 제약 위반은 409 `ALREADY_EXISTS`(고유) 또는 422 `BUSINESS_RULE_VIOLATION`(CHECK)으로 주고 오류 로그를 남긴다.

## 7. 보안 규칙

| 항목 | 규칙 |
| --- | --- |
| 기본 | 경로는 기본 거부. 로그인이 필요한 곳은 `/api/v1/admin/**`와 `/api/v1/csrf`이고, 그 밖의 `/api/v1/**`는 공개 API다. 공개 API 목록은 시험(`PublicEndpointInventoryTests`)에 적고, 목록에 없는 공개 API가 생기면 CI가 실패한다. 그 밖의 경로(버전 없는 경로, 열지 않은 Actuator)는 401 [M4 구현] |
| 세션 | 로그인하지 않은 요청에는 세션을 만들지 않는다(공개 API, 로그인 없는 쓰기 포함). 예외는 운영자 초대 확인(`POST /v1/admin-invitations:claim`)으로, 로그인까지 초대를 들고 가려고 세션을 만든다. 로그인하면 세션 번호가 바뀐다([0022](../decisions/0022-operator-invitation-links.md)) |
| CSRF(세션 있음) | 화면이 `GET /api/v1/csrf`로 받은 토큰을 `X-XSRF-TOKEN` 헤더로 보냄. 토큰은 서버 세션에 저장(`HttpSessionCsrfTokenRepository`) |
| CSRF(세션 없음) | 로그인 없는 쓰기는 `Origin`이 화면 출처(`matfollow.web.origins`, 운영 `https://www.matfollow.com`)에 있거나, `Origin`이 없고 `Sec-Fetch-Site: same-origin`일 때만 받는다. 그 밖은 403 `CSRF_INVALID`(`PublicWriteOriginFilter`) [M4 PR C2 구현] |
| 운영 API | 두 요소(OAuth2 + WebAuthn)를 거친 세션 + 메서드별 권한. 모든 쓰기와 개인정보 조회는 `admin_audit_logs`에 남김. 로그인하지 않았으면 401 `AUTHENTICATION_REQUIRED`, CSRF 토큰이 없거나 틀리면 403 `CSRF_INVALID`. 요청마다 활성 운영자인지 DB에서 확인하고, 해제·탈퇴했으면 세션을 끝내고 401. 패스키 요소가 없으면 403 `MFA_REQUIRED`, 권한이 없으면 403 `PERMISSION_DENIED` [M4 PR A·B·C1 구현] |
| 요청 제한 | 로그인 없는 쓰기: IP별 1분 제한 + 서비스 전체 1시간 한도(DB 행 수). 로그인 시도: IP별 1분 20번(소셜 로그인 시작·콜백, 패스키 옵션·인증, 초대 확인을 함께 셈, [0026](../decisions/0026-login-rate-limit.md)). 넘으면 429 + `Retry-After`(초) |
| 입력 크기 | 요청 본문 최대 64KB(일괄 등록 업로드 제외). 넘으면 413 `PAYLOAD_TOO_LARGE`(한도 적용은 M4 이후) |
| 외부 호출 | Spring Boot 표준 `spring.http.clients`로 연결 2초·읽기 5초, 리다이렉트를 따라가지 않음 |
| 응답 헤더 | `X-Content-Type-Options: nosniff`, `Cache-Control`(4.3). CSP·`frame-ancestors`는 Nuxt가 HTML 응답에 붙임 |
| CORS | 열지 않음. Phase 2 앱의 출처만 그때 허용 목록에 더함 |

권한 시험표(모든 API × 비회원, 2단계 전 운영자, 권한 없는 운영자, 권한 있는 운영자)가 CI에서 돈다. 새 운영 API는 10장의 권한 이름과 함께 시험표에 한 줄을 더해야 CI가 통과한다. 시험표의 원본은 `AdminPermissionMatrixTests`이고, 권한은 메서드의 `@RequiresPermission`으로 붙인다([0021](../decisions/0021-operator-permission-checks.md)) [M4 PR C1 구현].

## 8. 엔드포인트 색인: 공개·로그인 없는 쓰기

"캐시"의 공개는 4.3의 공개 읽기 헤더다. "M"은 만드는 마일스톤이나 단계다(M3: API 공통 틀, M4: 로그인, 3단계: 입력 도구, 4단계: 웹 공개).

### 8.1 공통

| 메서드·경로 | 설명 | 인증 | 캐시 | M |
| --- | --- | --- | --- | --- |
| `GET /v1/site-settings` | 공개 허용 목록에 있는 운영 설정만(점검 모드 안내 등). 견본 API | 없음 | 공개 | M3 |
| `GET /v1/csrf` | CSRF 토큰 `{ "headerName": "X-XSRF-TOKEN", "token": "…" }`. 세션이 있을 때만 | 세션 | no-store | M4 |
| `POST /v1/admin-invitations:claim` | 운영자 초대 확인. 본문 `{ "token": "…" }`(base64url 43자). 맞으면 세션에 초대를 담고 204, 화면은 이어서 소셜 로그인으로 보낸다. 쓸 수 없으면 400 `INVITATION_INVALID`. 화면 출처에서만(7장) | 없음(출처 확인) | no-store | M4 |
| `GET /v1/site-documents/{kind}` | 게시된 최신 판의 약관·처리방침·공지(`terms`, `privacy`, `notice`). `?version=`으로 이전 판 | 없음 | 공개 | 4단계 |
| `GET /v1/common-codes/{group}` | 화면 선택지(문의 유형, 음식 종류). 활성 코드와 한국어 이름 | 없음 | 공개 | 4단계 |

`GET /v1/site-settings` 응답 예:

```json
{
  "maintenance": { "enabled": false, "message": null }
}
```

`site_settings` 표에는 공개 여부 열이 없으므로, 코드에 둔 공개 허용 키 목록에 있는 설정만 돌려준다(M3 결정). 키를 더할 때 공개해도 되는지 PR에서 확인한다. 키별 값 형식과 공개 여부는 [데이터베이스 설계서 8.1](database-design.md#81-운영-설정-키site_settings)에 있다. `operator_alert_emails`·`holidays`는 공개하지 않는다.

### 8.2 지도·가게·검색(`content` 모듈의 공개 읽기, [0031](../decisions/0031-public-read-api.md))

| 메서드·경로 | 설명 | 인증 | 캐시 | M |
| --- | --- | --- | --- | --- |
| `GET /v1/map/pins` | 화면 영역 안의 공개 가게 핀(GeoJSON). 지도 아래 목록도 이 결과를 그대로 쓴다([0031](../decisions/0031-public-read-api.md)) | 없음 | 공개 | 4단계 |
| `GET /v1/places/{publicId}` | 가게 상세(근거, 영업시간, 링크, 영업 상태) | 없음 | 공개 | 4단계 |
| `GET /v1/areas/{sigunguCode}` | 지역 페이지(시·군·구 코드 5자리)의 가게 목록 | 없음 | 공개 | 4단계 |
| `GET /v1/search` | 가게·출연자·채널 통합 검색 | 없음 | 공개 | 4단계 |
| `GET /v1/seo/sitemap-entries` | 검색 노출 기준을 채운 가게·영상·출연자·지역 주소와 마지막 확인일(Nuxt가 sitemap을 만듦) | 없음 | 공개 | 4단계 |

**`GET /v1/map/pins`**

| 매개변수 | 필수 | 설명 |
| --- | --- | --- |
| `bbox` | 예 | `서경,남위,동경,북위`(WGS84). 경도 -180~180, 위도 -90~90, 서 < 동, 남 < 북. 넓이가 줌에 비해 너무 크면 400 |
| `zoom` | 예 | 0~22 정수 |
| `personId` | 아니요 | 출연자 `publicId`로 거름 |
| `foodGroup` | 아니요 | 공통 코드 `food_group` |
| `openNow` | 아니요 | `true`면 지금 영업 중인 가게만(가게 시간대 기준, F-10) |

응답(`application/geo+json`):

```json
{
  "type": "FeatureCollection",
  "features": [
    {
      "type": "Feature",
      "id": "k3m9x2p7qa",
      "geometry": { "type": "Point", "coordinates": [126.9910, 37.5663] },
      "properties": {
        "name": "을지로 ○○집",
        "slug": "을지로-○○집",
        "address": "서울특별시 중구 을지로 ○○",
        "status": "open",
        "visitCount": 3,
        "foodGroup": null
      }
    }
  ],
  "truncated": false
}
```

한 번에 최대 1,000개를 준다. 넘으면 근거 수가 많은 순으로 자르고 `truncated: true`(GeoJSON의 외부 멤버, RFC 7946 6.1)를 준다. 화면은 핀을 묶어 그리고, 확대하면 다시 부른다.

지도 아래 목록(FR-MAP-04)은 따로 부르지 않고 핀 결과를 같은 순서로 보인다. 가까운 순은 기기에서 계산하고 위치를 서버로 보내지 않는다(POL-LOC-01).

**`GET /v1/places/{publicId}`** 응답의 주요 필드:

| 필드 | 설명 |
| --- | --- |
| `publicId`, `slug`, `name` | 화면은 `slug`가 주소와 다르면 바른 주소로 301 |
| `address`, `location` | `location`은 `{ "longitude": …, "latitude": … }` |
| `status`, `closedOn` | `open`·`closed`·`unknown`. 폐업이면 `nearbyPlaces`(근처 근거 가게 최대 5곳)도 줌 |
| `verifiedAt` | 마지막 확인일. 화면에 보이고 JSON-LD `dateModified`에 같은 값 |
| `ownerChangedOn` | 업주가 바뀐 날. 이보다 앞선 근거에 "이전 운영자 때 영상" |
| `hours` | 요일(ISO 1~7)별 시간대 목록과 `timezone` |
| `links` | `kind`, `service`, `url`. 예약 링크가 없으면 화면이 예약 버튼을 숨김 |
| `visits` | 공개 근거만. 각 근거의 `media`(publicId, 플랫폼, 외부 번호, 제목, 게시일, 광고 표시), `channel`, `people`(이름만, 사진 없음), `sceneSec`, `summary`, `menus`, `beforeOwnerChange` |
| `indexable` | 검색 노출 기준 충족 여부. `false`면 화면이 `noindex` |

숨김 조치 중이거나 공개 근거가 하나도 없거나 삭제 표시된 가게는 404다.

**`GET /v1/search`**: `q`(1~50자, 필수), `type`(`place`·`person`·`channel`, 여러 개는 쉼표). 결과는 종류별 묶음이고 종류마다 최대 20건이다(쪽 나누기 없음). 숫자만 길게 이어진 검색어(전화번호 등)도 검색은 하지만 행동 로그에는 가려서 남긴다(F-18).

### 8.3 영상·출연자(`content` 모듈의 공개 읽기)

| 메서드·경로 | 설명 | 인증 | 캐시 | M |
| --- | --- | --- | --- | --- |
| `GET /v1/media/{publicId}` | 이 영상 속 맛집(공개 근거의 가게 목록) | 없음 | 공개 | 4단계 |
| `GET /v1/media:lookup?url=` | 영상 주소로 찾기. 등록된 영상이면 `publicId`와 가게 목록, 없으면 404 | 없음 | 공개(5분) | 4단계 |
| `GET /v1/people/{publicId}` | 출연자 페이지: 이름, 채널·프로그램, 다녀간 가게 목록 | 없음 | 공개 | 4단계 |

`media:lookup`은 주소를 서버의 플랫폼별 해석기로 정규화한 뒤 `(platform_code, external_id)`로 찾는다(F-01, F-09). 해석할 수 없는 주소는 400 `UNSUPPORTED_URL`이다. 영상이 있어도 공개 근거가 없으면 404다.

### 8.4 문의·제보·행동 로그(`operation` 모듈, 로그인 없는 쓰기)

| 메서드·경로 | 설명 | 인증 | M |
| --- | --- | --- | --- |
| `POST /v1/inquiries` | 제보·문의·개인정보 요청 접수 | 없음(출처 확인) | 4단계 |
| `POST /v1/privacy-verifications` | 개인정보 요청 본인 확인(메일의 확인 링크 토큰) | 없음(출처 확인) | 4단계 |
| `POST /v1/events` | 행동 로그 묶음(최대 20건) | 없음(출처 확인) | 4단계 |
| `POST /v1/client-errors` | 화면 오류 보고 | 없음(출처 확인) | M5 |

**`POST /v1/inquiries`** 요청:

```json
{
  "typeCode": "info_error",
  "requesterType": "visitor",
  "placeId": "k3m9x2p7qa",
  "body": "영업시간이 바뀌었어요. 월요일은 쉽니다.",
  "linkUrl": "https://www.instagram.com/…",
  "replyEmail": "someone@example.com",
  "replyConsent": true,
  "privacyKind": null,
  "website": "",
  "elapsedMs": 8200
}
```

| 필드 | 규칙 |
| --- | --- |
| `typeCode` | 공통 코드 `inquiry_type`의 활성 코드 |
| `requesterType` | `visitor` 또는 `owner`(Phase 1). `member`는 Phase 2 |
| `placeId` | 가게 `publicId`. 가게 관련 유형이면 필수 |
| `body` | 1~1,000자 |
| `linkUrl` | 500자 이하, `https://`로 시작하고 사용자 정보(`user@`)가 없는 주소. 공식 홈페이지도 받으므로 사이트 목록으로 거르지 않는다. 영상 제보면 필수 |
| `replyEmail` | 254자 이하. 개인정보 요청이면 필수, 그 밖은 선택 |
| `replyConsent` | 회신 이메일을 넣으면 `true`여야 한다(수집·이용 동의, `inquiries.consented_at`) |
| `privacyKind` | `typeCode`가 `privacy_request`일 때 필수: `access`·`correction`·`deletion`·`suspension` |
| `website` | 허니팟. 화면에서 보이지 않는 칸이라 값이 있으면 봇으로 보고 202를 주되 저장하지 않음 |
| `elapsedMs` | 화면을 연 뒤 제출까지 걸린 시간. 최소 작성 시간(3초)보다 짧으면 위와 같이 처리 |

응답은 **202 Accepted**와 `{ "status": "received", "dueOn": "2026-12-16" }`(목표 처리 기한, FR-INQ-04)다. 봇으로 본 요청도 같은 모양으로 답한다. 로그인하지 않은 요청자는 접수 건을 다시 조회할 수 없으므로 `Location`을 주지 않는다(201 대신 202인 이유). 회신 이메일이 있으면 같은 트랜잭션에서 접수 확인 메일을 `mail_outbox`에 넣는다. 개인정보 요청이면 본인 확인 메일을 넣는다.

**`POST /v1/privacy-verifications`**: `{ "token": "…" }`. 토큰은 서버가 서명한 값(문의 번호 + 만료 시각, 24시간)이라 DB에 따로 저장하지 않는다. 성공하면 `inquiries.verified_at`을 채우고 204. 틀렸거나 만료되면 400 `VERIFICATION_TOKEN_INVALID`.

**`POST /v1/events`**: 화면이 `navigator.sendBeacon`으로 보낸다. `sendBeacon`은 응답을 기다리지 않고 헤더를 고를 수 없으므로 `Content-Type: text/plain`의 JSON 본문도 받는다. 응답은 204이고 실패해도 화면에 영향이 없다.

```json
{
  "anonId": "9b2f6c1e-…",
  "device": "mobile",
  "events": [
    { "type": "place_view", "occurredAt": "2026-12-10T03:00:00Z", "placeId": "k3m9x2p7qa", "entry": "search" },
    { "type": "directions_click", "occurredAt": "2026-12-10T03:00:12Z", "placeId": "k3m9x2p7qa", "props": { "app": "kakao_map" } }
  ]
}
```

`type`과 `props`의 키는 서버가 정한 목록만 받고, 위치·이메일처럼 정해지지 않은 값은 버린다(F-18).

## 9. 엔드포인트 색인: 운영 API(`/v1/admin`)

모두 두 요소 세션과 아래 권한이 필요하다. 목록은 4.2 형식에 `totalSize`를 더한다. 쓰기는 `If-Match`(5장)가 필요하고 활동 기록에 남는다.

### 9.1 세션과 계정

| 메서드·경로 | 설명 | 권한 | M |
| --- | --- | --- | --- |
| `GET /v1/admin/me` | 내 회원 번호(공개용), 닉네임, 역할, 권한 목록, 인증 요소, 패스키가 있는지(`hasPasskey`. 화면이 첫 패스키 등록과 패스키 인증 중 어디로 갈지 고른다) | (로그인만) | M4 |
| `POST /v1/admin/me/passkeys:createOptions` | 패스키 등록 옵션(WebAuthn `PublicKeyCredentialCreationOptionsJSON`). 패스키가 없으면 1단계 세션으로 부를 수 있다 | (로그인만) | M4 |
| `POST /v1/admin/me/passkeys` | 패스키 등록(`label`, `credential`). 201 + `Location` | (로그인만) | M4 |
| `GET /v1/admin/me/passkeys` | 내 패스키 목록 | (로그인만) | M4 |
| `DELETE /v1/admin/me/passkeys/{credentialId}` | 내 패스키 해제(마지막 하나는 해제 불가) | (로그인만) | M4 |

로그인 경로(Spring Security, 버전 없음): `GET /api/oauth2/authorization/{kakao|google}`, `GET /api/login/oauth2/code/{registrationId}`, 패스키 인증 `POST /api/webauthn/authenticate/options`·`POST /api/login/webauthn`, 로그아웃 `POST /api/logout`. Spring Security 기본 경로 앞에 `/api`를 붙여 Nuxt 프록시를 거치게 한다. 패스키 등록은 Spring Security 필터 대신 위 운영 API로 한다([0020](../decisions/0020-passkey-second-factor.md)). `GET /admin/me`는 패스키 요소가 없어도 부를 수 있어야 화면이 "패스키를 등록하거나 인증하세요" 단계로 안내한다.

M4 PR A에서 구현한 동작([0019](../decisions/0019-operator-login-and-session.md)):

| 경로 | 동작 |
| --- | --- |
| `GET /api/oauth2/authorization/{kakao\|google}` | 공급자 인가 화면으로 302. `scope=openid`, `state`, `nonce`, PKCE(`code_challenge_method=S256`). 인가 요청을 담으려고 이때 세션이 생긴다 |
| `GET /api/login/oauth2/code/{registrationId}` | 성공: 세션 번호를 바꾸고 302 `/admin`. 등록되지 않은 계정: 302 `/admin/login?error=not_registered`(행을 만들지 않음). 단 초대를 확인한 세션이면 그 초대로 운영자를 등록하고 302 `/admin`, 그사이 초대가 만료·취소됐으면 302 `/admin/login?error=invitation_invalid`(행을 만들지 않음, [0022](../decisions/0022-operator-invitation-links.md)). 그 밖의 실패(`state` 불일치, 토큰 검증 실패 등): 302 `/admin/login?error=login_failed` |
| `POST /api/logout` | CSRF 토큰 필요. 서버 세션을 지우고 쿠키를 만료시킨 뒤 204 |
| `GET /api/v1/admin/me` | 200, `Cache-Control: no-store`. 지금 쓰는 패스키 요소가 없어도 된다 |

M4 PR B에서 구현한 동작([0020](../decisions/0020-passkey-second-factor.md)):

| 경로 | 동작 |
| --- | --- |
| `/api/v1/admin/**`(아래 예외 말고) | 소셜 로그인과 패스키 두 요소를 거친 세션만. 1단계 세션은 403 `MFA_REQUIRED` |
| `POST /api/v1/admin/me/passkeys:createOptions` | 200 등록 옵션(챌린지는 서버 세션에 둠). 패스키가 있는데 2단계를 거치지 않았으면 403 `MFA_REQUIRED` |
| `POST /api/v1/admin/me/passkeys` | 옵션을 받은 같은 세션에서. 201 `{id, label, createdAt, lastUsedAt}`. 옵션이 없거나 출처·챌린지·형식이 틀리면 400 `PASSKEY_INVALID`, 이름이 비었으면 400 `VALIDATION_FAILED`. 활동 기록 `passkey_register` |
| `GET /api/v1/admin/me/passkeys` | 200 `{items, nextPageToken: ""}`. 등록 순서대로 |
| `DELETE /api/v1/admin/me/passkeys/{credentialId}` | 204. 남의 것이면 404, 마지막 하나면 422 `LAST_PASSKEY_REQUIRED`. 활동 기록 `passkey_delete` |
| `POST /api/webauthn/authenticate/options` | 1단계 세션에서만(아니면 401, CSRF 토큰 없으면 403 `CSRF_INVALID`). 200 인증 옵션(`PublicKeyCredentialRequestOptionsJSON`, 내 패스키만 허용) |
| `POST /api/login/webauthn` | 본문은 `navigator.credentials.get()`의 결과(`AuthenticationResponseJSON`). 성공 204, 세션 번호와 CSRF 토큰을 새로 만든다. 서명·출처가 틀리거나 다른 운영자의 패스키면 401 `PASSKEY_REJECTED`(1단계 세션은 남음) |

`GET /api/v1/admin/me` 응답 예(필드의 원본은 OpenAPI 문서의 `AdminMe`):

```json
{
  "publicId": "a1b2c3d4e5",
  "nickname": "운영자",
  "role": { "code": "owner", "name": "소유자" },
  "permissions": ["admin.manage", "admin.read", "analytics.read"],
  "factors": ["oauth2"]
}
```

`permissions`는 소유자면 코드의 모든 권한(10장), 아니면 `role_permissions`에 연결된 것 중 코드에 있는 이름만이다. `factors`는 이 세션이 거친 인증 요소(`oauth2`, `passkey`)다.

### 9.2 대시보드·분석

| 메서드·경로 | 설명 | 권한 | M |
| --- | --- | --- | --- |
| `GET /v1/admin/dashboard` | 오늘 할 일 건수, 차별점 기준(SLO) 4개, 성공 지표 | `dashboard.read` | 3단계 |
| `GET /v1/admin/analytics/search-terms` | 기간별 상위 검색어, 결과 0건 검색어 | `analytics.read` | 4단계 |
| `GET /v1/admin/analytics/funnel` | 가게 조회 대비 길찾기·예약 클릭, 2주 재방문, 들어온 길 | `analytics.read` | 4단계 |

### 9.3 콘텐츠 입력(`content`)

| 메서드·경로 | 설명 | 권한 | M |
| --- | --- | --- | --- |
| `GET /v1/admin/intake-items` | 대기열(`status=waiting`, [0029](../decisions/0029-content-input-api.md)) | `intake.read` | 3단계 |
| `POST /v1/admin/intake-items` | 링크 넣기(휴대폰 공유·붙여넣기). 같은 영상이 이미 있으면 그 콘텐츠를 알려 줌 | `intake.create` | 3단계 |
| `POST /v1/admin/intake-items/{id}:claim` | 입력 시작("입력 중" 표시, 30분) | `media.edit` | 3단계 |
| `POST /v1/admin/intake-items/{id}:release` | 입력 놓기 | `media.edit` | 3단계 |
| `POST /v1/admin/intake-items/{id}:skip` | 대기열에서 제외(사유) | `media.edit` | 3단계 |
| `POST /v1/admin/media-items` | 콘텐츠 등록(주소 → 해석 → 확인한 제목·채널·게시일) | `media.edit` | 3단계 |
| `GET /v1/admin/media-items` | 콘텐츠 목록(상태·채널·게시일) | `media.read` | 3단계 |
| `GET /v1/admin/media-items/{publicId}` | 콘텐츠 상세(근거·출연자 포함) | `media.read` | 3단계 |
| `PATCH /v1/admin/media-items/{publicId}` | 제목·채널·프로그램·게시일·광고 표시 고치기 | `media.edit` | 3단계 |
| `PUT /v1/admin/media-items/{publicId}/people` | 콘텐츠별 출연자(고정 출연자 기본 + 게스트) | `media.edit` | 3단계 |
| `POST /v1/admin/media-items/{publicId}:skip` | 영상 전체 제외(해외, 이해관계 등) | `media.publish` | 3단계 |
| `POST /v1/admin/media-items/{publicId}/visits` | 가게 연결(근거 초안) | `media.edit` | 3단계 |
| `PATCH /v1/admin/visits/{id}` | 장면 시각·요약·메모 고치기 | `media.edit` | 3단계 |
| `PUT /v1/admin/visits/{id}/menus` | 메뉴 목록 | `media.edit` | 3단계 |
| `POST /v1/admin/visits/{id}:publish` | 공개(체크리스트 확인) | `media.publish` | 3단계 |
| `POST /v1/admin/visits/{id}:skip` | 이 가게만 제외(사유) | `media.publish` | 3단계 |
| `POST /v1/admin/visits/{id}:unlink` | 연결 오류로 해제(사유) | `media.publish` | 3단계 |
| `POST /v1/admin/imports` | 일괄 등록 업로드(엑셀에서 저장한 CSV UTF-8, `multipart/form-data`의 `file`) → 202 + 진행 상태 주소([0030](../decisions/0030-bulk-import-csv.md)) | `media.import` | 3단계 |
| `GET /v1/admin/imports/{id}` | 일괄 등록 진행 상태와 행별 결과 | `media.import` | 3단계 |

출연자·채널·프로그램·플랫폼:

| 메서드·경로 | 설명 | 권한 |
| --- | --- | --- |
| `GET·POST /v1/admin/people`, `GET·PATCH·DELETE /v1/admin/people/{publicId}` | 출연자 | `person.read`·`person.edit` |
| `GET·POST /v1/admin/channels`, `GET·PATCH·DELETE /v1/admin/channels/{id}` | 채널 | `person.read`·`person.edit` |
| `GET·POST /v1/admin/programs`, `GET·PATCH·DELETE /v1/admin/programs/{id}`, `PUT /v1/admin/programs/{id}/hosts` | 프로그램과 고정 출연자 | `person.read`·`person.edit` |
| `GET /v1/admin/platforms`, `PATCH /v1/admin/platforms/{code}` | 플랫폼(종료일, 약관 확인일) | `setting.read`·`setting.edit` |

### 9.4 가게(`place`)

| 메서드·경로 | 설명 | 권한 | M |
| --- | --- | --- | --- |
| `GET /v1/admin/places` | 가게 검색(상호·별칭·초성, 상태, 마지막 확인일) | `place.read` | 3단계 |
| `GET /v1/admin/license-places` | 인허가 검색(상호·주소, 영업 여부). 가게 연결 때 함께 검색 | `place.read` | 3단계 |
| `POST /v1/admin/places` | 가게 등록: 인허가에서(`licenseMgmtNo`) 또는 직접 등록(상호·주소·좌표) | `place.edit` | 3단계 |
| `GET /v1/admin/places/{publicId}` | 가게 상세(공개 여부와 무관, 상태 이력·조치 포함) | `place.read` | 3단계 |
| `PATCH /v1/admin/places/{publicId}` | 상호·주소·좌표·분류·마지막 확인일·업주 변경일 | `place.edit` | 3단계 |
| `PUT /v1/admin/places/{publicId}/hours` | 영업시간 | `place.edit` | 3단계 |
| `PUT /v1/admin/places/{publicId}/links` | 외부 링크 | `place.edit` | 3단계 |
| `PUT /v1/admin/places/{publicId}/names` | 별칭·번역 이름 | `place.edit` | 3단계 |
| `DELETE /v1/admin/places/{publicId}` | 삭제 표시(휴지통으로) | `place.delete` | 3단계 |
| `POST /v1/admin/places/{publicId}/status-events` | 영업 상태 확인 기록(폐업·영업 중·확인 필요 + 근거) | `place.edit` | 3단계 |
| `GET /v1/admin/place-license-candidates` | 연결 후보(대기) | `place.read` | 2단계 |
| `POST /v1/admin/place-license-candidates/{id}:link` | 후보를 연결 | `place.edit` | 2단계 |
| `POST /v1/admin/place-license-candidates/{id}:reject` | 다른 가게로 판정 | `place.edit` | 2단계 |
| `GET /v1/admin/places/{publicId}/restrictions` | 노출 조치 이력 | `restriction.read` | 4단계 |
| `POST /v1/admin/places/{publicId}/restrictions` | 노출 조치 시작(종류·사유·기간·관련 문의) | `restriction.apply` | 4단계 |
| `POST /v1/admin/place-restrictions/{id}:end` | 조치 일찍 끝내기 | `restriction.apply` | 4단계 |

### 9.5 문의·개인정보(`operation`)

| 메서드·경로 | 설명 | 권한 | M |
| --- | --- | --- | --- |
| `GET /v1/admin/inquiries` | 문의 목록(유형·상태·기한 넘김·개인정보 요청) | `inquiry.read` | 4단계 |
| `GET /v1/admin/inquiries/{id}` | 문의 상세. 회신 이메일은 가려서(`s***@example.com`) 줌 | `inquiry.read` | 4단계 |
| `PATCH /v1/admin/inquiries/{id}` | 상태·관리자 메모 | `inquiry.handle` | 4단계 |
| `POST /v1/admin/inquiries/{id}:reply` | 회신 메일 보내기(템플릿 + 본문 → `mail_outbox`) | `inquiry.reply` | 4단계 |
| `POST /v1/admin/inquiries/{id}:reveal-email` | 회신 이메일 원문 보기(사유, 활동 기록) | `privacy.read` | 4단계 |
| `POST /v1/admin/inquiries/{id}/owner-verifications` | 가게 관계자 확인 결과 기록. 리뷰 삭제 요청과 함께 만든다(POL-INQ-05) | `inquiry.handle` | Phase 2 |
| `POST /v1/admin/inquiries/{id}:export` | 개인정보 열람 요청의 내보내기: 그 이메일로 받은 문의 기록 JSON(사유 필수, 본인 확인 뒤, [0033](../decisions/0033-inquiries-mail-and-events.md)) | `privacy.export` | 4단계 |
| `POST /v1/admin/inquiries/{id}:to-intake` | 영상 제보를 대기열로 보내기 | `intake.create` | 4단계 |

### 9.6 기록·작업·시스템

| 메서드·경로 | 설명 | 권한 | M |
| --- | --- | --- | --- |
| `GET /v1/admin/audit-logs` | 활동 기록(운영자·기간·행동·대상·정보주체) | `audit.read` | M4 |
| `POST /v1/admin/audit-logs:export` | 활동 기록 내보내기(사유 필수) | `audit.export` | M4 |
| `POST /v1/admin/audit-logs/{id}:revert` | 변경 이력에서 이전 값으로 되돌리기(새 변경으로 남음) | 대상 자원의 `*.edit` | 3단계 |
| `GET /v1/admin/mail-outbox` | 메일 발송 상태(받는 주소는 가림) | `mail.read` | 4단계 |
| `POST /v1/admin/mail-outbox/{id}:retry` | 실패한 메일 다시 보내기 | `mail.retry` | 4단계 |
| `GET /v1/admin/sync-runs` | 정기 작업 실행 기록 | `job.read` | 2단계 |
| `POST /v1/admin/jobs/{job}:run` | 정기 작업 다시 실행(`license`, `link_check` 등) | `job.run` | 2단계 |
| `GET /v1/admin/system-status` | 앱 버전·커밋, 마이그레이션 버전, 마지막 백업, DB 연결 사용률, 점검 모드 | `system.read` | M6 |
| `GET /v1/admin/trash` | 휴지통(삭제 표시한 가게·콘텐츠·출연자, 해제한 근거) | `trash.read` | 3단계 |
| `POST /v1/admin/trash/{type}/{id}:restore` | 되살리기 | `trash.restore` | 3단계 |

### 9.7 설정·권한

| 메서드·경로 | 설명 | 권한 | M |
| --- | --- | --- | --- |
| `GET /v1/admin/site-settings`, `PATCH /v1/admin/site-settings/{key}` | 운영 설정(점검 모드, 운영 알림 받는 주소, 공휴일, 요청 한도). 저장 전에 키별 형식을 검사하고 틀리면 422 | `setting.read`·`setting.edit` | M3·4단계 |
| `GET·POST /v1/admin/site-documents`, `POST /v1/admin/site-documents/{id}:publish` | 약관·처리방침·공지 판 관리(게시한 판은 고치지 않음) | `document.read`·`document.publish` | 4단계 |
| `GET·POST /v1/admin/message-templates`, `POST /v1/admin/message-templates/{id}:publish`, `POST /v1/admin/message-templates/{id}:test-send` | 메일 템플릿 판 관리, 미리보기, 시험 발송 | `template.read`·`template.edit` | 4단계 |
| `GET·POST /v1/admin/blocked-terms`, `DELETE /v1/admin/blocked-terms/{id}` | 금지어 | `setting.read`·`setting.edit` | 3단계 |
| `GET·POST /v1/admin/common-codes`, `PATCH /v1/admin/common-codes/{group}/{code}` | 공통 코드와 언어별 이름 | `setting.read`·`setting.edit` | 3단계 |
| `GET /v1/admin/permissions` | 코드에 정의된 권한 목록 | `role.read` | M4 |
| `GET·POST /v1/admin/roles`, `PATCH·DELETE /v1/admin/roles/{code}`, `PUT /v1/admin/roles/{code}/permissions` | 역할과 권한 연결 | `role.read`·`role.manage` | M4 |
| `GET /v1/admin/admins` | 관리자 지정 목록 | `admin.read` | M4 |
| `GET·POST /v1/admin/invitations`, `POST /v1/admin/invitations/{id}:revoke` | 운영자 초대(1회용 링크, 7일 만료)와 취소. 받은 사람이 링크로 로그인하면 운영자로 등록된다([0022](../decisions/0022-operator-invitation-links.md)) | `admin.read`·`admin.manage` | M4 |
| `POST /v1/admin/admins/{id}:revoke` | 관리자 해제(그 사람의 세션 모두 삭제) | `admin.manage` | M4 |
| `POST /v1/admin/admins/{id}:resetPasskeys` | 다른 운영자의 패스키 초기화(POL-AUTH-06, [0023](../decisions/0023-operator-admin-commands-and-passkey-reset.md)) | `admin.manage` | M4 |

M4 PR C1에서 구현한 동작([0021](../decisions/0021-operator-permission-checks.md)):

| 경로 | 동작 |
| --- | --- |
| `GET /api/v1/admin/admins` | 200 `{items, nextPageToken: "", totalSize}`. 끝나지 않은 지정만, 시작 순서대로. 항목은 `id`(지정 번호, 문자열), `publicId`, `nickname`, `role{code,name}`, `startsAt`, `endsAt`, `etag` |
| `POST /api/v1/admin/admins/{id}:revoke` | `If-Match` 필요(없으면 428, 다르면 412). 200 + 바뀐 지정. 그 사람의 세션을 모두 지우고 활동 기록 `revoke`. 이미 끝났으면 409 `STATE_CONFLICT`, 마지막 소유자면 422 `LAST_OWNER_REQUIRED`, 없으면 404 |
| `GET /api/v1/admin/permissions` | 200 `{items: ["dashboard.read", …], nextPageToken: ""}`. 코드의 권한 목록 |

M4 PR C3에서 구현한 동작([0023](../decisions/0023-operator-admin-commands-and-passkey-reset.md)):

| 경로 | 동작 |
| --- | --- |
| `POST /api/v1/admin/admins/{id}:resetPasskeys` | 본문 `{reason}`(본인 확인 방법, 1~200자), `If-Match` 필요. 200 `{publicId, removedPasskeys, notified}`. 그 운영자의 패스키를 모두 지우고 세션을 모두 끊고, 활동 기록 `passkey_reset`(사유 포함)을 남기고, 운영 알림 받는 주소 모두에 `passkey_reset` 메일을 발송함에 넣는다. 자기 자신이거나 받는 주소가 없으면 422 `BUSINESS_RULE_VIOLATION`, 해제된 지정이면 409, 없으면 404 |

M4 PR C2에서 구현한 동작([0022](../decisions/0022-operator-invitation-links.md)):

| 경로 | 동작 |
| --- | --- |
| `POST /api/v1/admin/invitations` | 본문 `{roleCode, nickname}`. 201 + `Location` + `{id, role{code,name}, nickname, status: "pending", createdAt, expiresAt, token, etag}`. `token`은 이 응답에서만 준다. 없거나 지운 역할이면 422 `BUSINESS_RULE_VIOLATION`. 활동 기록 `invite` |
| `GET /api/v1/admin/invitations` | 200 `{items, nextPageToken: "", totalSize}`. 최근 것부터. 항목은 `id`, `role`, `nickname`, `createdBy`(공개 번호), `status`(`pending`·`accepted`·`revoked`·`expired`), `createdAt`, `expiresAt`, `acceptedAt`, `acceptedPublicId`, `revokedAt`, `etag`. 토큰은 없다 |
| `POST /api/v1/admin/invitations/{id}:revoke` | `If-Match` 필요. 200 + 바뀐 초대(`status: "revoked"`). 이미 쓰였거나 취소됐으면 409 `STATE_CONFLICT`. 활동 기록 `revoke` |
| `GET /api/v1/admin/roles` | 200 `{items, nextPageToken: "", totalSize}`. 지우지 않은 역할, 기본 역할 먼저. 항목은 `code`, `name`, `description`, `system`, `permissions`(정렬, 소유자는 전체), `etag` |
| `POST /api/v1/admin/roles` | 본문 `{code, name, description?}`(`code`는 `^[a-z_]{1,30}$`). 201 + 권한 없는 역할. 코드가 이미 있으면(지운 역할 포함) 409 `ALREADY_EXISTS`. 활동 기록 `create` |
| `PATCH /api/v1/admin/roles/{code}` | `application/merge-patch+json`, 본문 `{name?, description?}`(`description: null`은 지움). `If-Match` 필요. 200 + 고친 역할. 다른 필드는 400. 활동 기록 `edit` |
| `PUT /api/v1/admin/roles/{code}/permissions` | 본문 `{permissions: [...]}`, `If-Match` 필요. 200 + 바뀐 역할(겹친 이름은 하나로). 없는 이름 400 `UNKNOWN_PERMISSION`, 소유자 422 `SYSTEM_ROLE_IMMUTABLE`. 더하면 `grant`, 빼면 `revoke`를 `{before, after}`와 함께 남김. 바뀐 권한은 다음 요청부터 적용 |
| `DELETE /api/v1/admin/roles/{code}` | `If-Match` 필요. 204(삭제 표시, 권한 연결도 지움). 기본 역할 422 `SYSTEM_ROLE_IMMUTABLE`, 끝나지 않은 지정이나 대기 중인 초대가 있으면 409 `STATE_CONFLICT` |

## 10. 권한 목록(제안)

권한 목록은 코드에 두고 이름은 Google IAM 형식인 `자원.동작`이다. 역할과 권한의 연결은 DB(`role_permissions`)에 있어 배포 없이 역할을 더한다. 아래는 9장의 API에서 뽑은 Phase 1 목록이고, M4에서 코드로 확정하면 그 목록이 원본이 된다.

| 권한 | 뜻 | 소유자 | 운영자(기본 제안) |
| --- | --- | --- | --- |
| `dashboard.read` | 대시보드 | ✓ | ✓ |
| `analytics.read` | 검색어·유입 분석 | ✓ | ✓ |
| `intake.read`, `intake.create` | 대기열 보기·넣기 | ✓ | ✓ |
| `media.read`, `media.edit` | 콘텐츠·근거 보기·입력 | ✓ | ✓ |
| `media.publish` | 근거 공개·제외·해제, 영상 제외 | ✓ | ✓ |
| `media.import` | 엑셀 일괄 등록 | ✓ | — |
| `person.read`, `person.edit` | 출연자·채널·프로그램 | ✓ | ✓ |
| `place.read`, `place.edit` | 가게·인허가·영업 상태 | ✓ | ✓ |
| `place.delete` | 가게 삭제 표시 | ✓ | — |
| `restriction.read`, `restriction.apply` | 노출 조치 | ✓ | ✓ |
| `inquiry.read`, `inquiry.handle`, `inquiry.reply` | 문의 처리·회신 | ✓ | ✓ |
| `privacy.read` | 회신 이메일 원문 보기 | ✓ | ✓ |
| `privacy.export` | 개인정보 열람 내보내기 | ✓ | — |
| `audit.read` | 활동 기록 보기 | ✓ | — |
| `audit.export` | 활동 기록 내보내기 | ✓ | — |
| `mail.read`, `mail.retry` | 메일 발송 | ✓ | ✓ |
| `job.read`, `job.run` | 정기 작업 | ✓ | — |
| `system.read` | 시스템 상태 | ✓ | — |
| `trash.read`, `trash.restore` | 휴지통 | ✓ | ✓ |
| `setting.read`, `setting.edit` | 운영 설정·금지어·공통 코드·플랫폼 | ✓ | — |
| `document.read`, `document.publish` | 약관·처리방침 게시 | ✓ | — |
| `template.read`, `template.edit` | 메일 템플릿 | ✓ | — |
| `role.read`, `role.manage` | 역할·권한 | ✓ | — |
| `admin.read`, `admin.manage` | 관리자 지정·해제, 운영자 초대 | ✓ | — |

소유자(`owner`)는 코드에서 모든 권한을 갖고, 지우거나 권한을 뺄 수 없다. 운영자 열은 설계 문서의 역할 표("근거 입력, 문의 처리, 노출 조치")를 따랐고, M4 PR C1에서 `role_permissions` 시드(`V202612101610`)로 확정했다. 권한 목록의 원본은 코드(`Permission`)다.

## 11. Phase 2에 더할 API

설계 문서 자원 지도의 회원 API다. 같은 규약을 따르고 이 문서에 장을 더한다.

| 묶음 | 주소 |
| --- | --- |
| 회원 | `/v1/me`, `/v1/me/export`(내 정보 내려받기), `/v1/me/consents`, `/v1/me/places`(저장), `/v1/me/identities`(로그인 연결) |
| 리스트 | `/v1/user-lists`, `/v1/user-lists/{id}/items` |
| 리뷰 | `/v1/places/{publicId}/reviews`, `/v1/reviews`, `/v1/review-flags`(`Idempotency-Key` 사용) |
| 맛팔·알림 | `/v1/follows`, `/v1/notifications` |
| 제보 | `/v1/submissions`(로그인한 회원의 근거 제보 → 대기열 `source=member`) |

중복 요청 방지(`Idempotency-Key` 헤더, IETF 초안)는 Phase 2 리뷰 작성부터 켠다. 같은 키에 다른 본문이면 422, 처리 중이면 409, 결과는 하루 보관한다. Phase 1의 로그인 없는 쓰기는 제출 중 버튼 비활성화, 허니팟, 요청 제한으로 막는다.

## 12. OpenAPI 3.1 문서 골격

코드에서 생성하는 OpenAPI 문서의 공통 부분이다. `OpenApiConfiguration`이 아래 값을 채우고, 엔드포인트(`paths`)는 컨트롤러에서 생성된다. 생성 결과가 이 골격과 다르면 생성 결과가 맞고 이 장을 고친다.

### 12.1 지금 생성되는 부분(M3)

```yaml
openapi: 3.1.0
info:
  title: 맛팔로우 API
  version: "1"
  description: 유튜버가 다녀간 맛집을 지도에서 찾는 서비스의 API
servers:
  - url: https://www.matfollow.com
paths:
  /api/v1/site-settings:   # 경로는 /api/v1/… 전체가 나온다
    get:
      tags: [operation]    # 컨트롤러가 속한 모듈 이름에서 자동으로 붙는다
      responses:
        "200": { ... }
        default:           # 모든 동작에 붙는다
          description: 오류
          content:
            application/problem+json:
              schema: { $ref: "#/components/schemas/Problem" }
components:
  schemas:
    Problem:
      type: object
      required: [type, title, status, code]
      properties:
        type: { type: string, format: uri }
        title: { type: string }
        status: { type: integer }
        detail: { type: [string, "null"] }
        instance: { type: [string, "null"] }
        code: { type: string, examples: [VALIDATION_FAILED] }
        traceId: { type: [string, "null"] }
        errors:
          type: array
          items:
            type: object
            required: [field, code]
            properties:
              field: { type: string }
              code: { type: string }
```

- 서버 주소는 출처(`https://www.matfollow.com`)만 적고 경로에 `/api/v1`을 그대로 둔다. 매핑 버전을 `ApiVersions.V1 = "v1"`로 적어 생성 경로가 실제 경로와 같게 했다.
- 태그는 모듈 이름(`place`·`content`·`operation`)이다. 운영 API의 태그(`admin` 등)는 운영 API가 생길 때 정한다.
- 응답 스키마의 속성은 모두 `required`다. 응답은 값이 없어도 필드를 빼지 않기 때문이다(4.1). null이 될 수 있는 필드는 JSpecify `@Nullable`에서 `type: [..., "null"]`로 나온다. 3.0의 `nullable`은 쓰지 않는다. `Problem`은 Spring이 빈 필드를 빼므로 `type`·`title`·`status`·`code`만 필수다.

### 12.2 해당 API와 함께 더할 부분(M4 이후)

아래는 그 값을 쓰는 API가 생길 때 같은 PR에서 `OpenApiConfiguration`에 더한다. 그 전에는 생성 문서에 없다. `securitySchemes`의 `session`·`csrf`와 동작별 `security`는 M4 PR A에서 더했다(`SecurityConfiguration`이 로그인 필요 경로 규칙과 같은 기준으로 붙인다).

```yaml
components:
  securitySchemes:
    session:
      type: apiKey
      in: cookie
      name: __session
      description: Spring Session JDBC 서버 세션. 운영 API는 OAuth2 + WebAuthn 두 요소가 필요하다
    csrf:
      type: apiKey
      in: header
      name: X-XSRF-TOKEN
  parameters:
    PageSize:
      name: pageSize
      in: query
      schema: { type: integer, minimum: 1, maximum: 100, default: 20 }
    PageToken:
      name: pageToken
      in: query
      schema: { type: string }
    IfMatch:
      name: If-Match
      in: header
      required: true
      schema: { type: string }
  schemas:
    PublicId:
      type: string
      pattern: "^[a-z0-9]{10}$"
  responses:   # 공통 오류 응답. 지금은 모든 동작의 default 응답이 Problem을 가리킨다
    BadRequest:
      description: 입력 오류
      content:
        application/problem+json:
          schema: { $ref: "#/components/schemas/Problem" }
    NotFound:
      description: 없음(비공개 포함)
      content:
        application/problem+json:
          schema: { $ref: "#/components/schemas/Problem" }
    PreconditionFailed:
      description: 다른 사람이 먼저 고침
      content:
        application/problem+json:
          schema: { $ref: "#/components/schemas/Problem" }
    TooManyRequests:
      description: 요청 제한
      headers:
        Retry-After:
          schema: { type: integer }
      content:
        application/problem+json:
          schema: { $ref: "#/components/schemas/Problem" }
```

- 공개 API는 `security: []`, 운영 API는 `security: [{ session: [], csrf: [] }]`(읽기는 `session`만)으로 표시한다.
- 운영 API는 OpenAPI 확장 `x-permission: place.edit`로 필요한 권한을 적는다. 권한 시험표가 이 값과 실제 `@PreAuthorize`가 같은지 확인하게 하면 문서와 코드가 어긋나지 않는다(M4 제안).
- 웹 타입 생성(`npm run api:types`)과 생성 결과가 커밋본과 같은지 보는 CI 검사는 화면이 처음 API를 부르는 M4 PR에서 더한다.

## 13. 참고 표준

| 주제 | 문서 |
| --- | --- |
| 오류 형식 | [RFC 9457 Problem Details for HTTP APIs](https://www.rfc-editor.org/rfc/rfc9457), [Spring MVC Error Responses](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-ann-rest-exceptions.html) |
| HTTP 의미·조건부 요청 | [RFC 9110 HTTP Semantics](https://www.rfc-editor.org/rfc/rfc9110), [RFC 6585](https://www.rfc-editor.org/rfc/rfc6585)(428·429) |
| 부분 수정 | [RFC 7396 JSON Merge Patch](https://www.rfc-editor.org/rfc/rfc7396) |
| 지도 | [RFC 7946 GeoJSON](https://www.rfc-editor.org/rfc/rfc7946) |
| 시각 | [RFC 3339](https://www.rfc-editor.org/rfc/rfc3339) |
| 버전·폐기 | [Spring API Versioning](https://docs.spring.io/spring-framework/reference/web/webmvc-versioning.html), [RFC 9745 Deprecation](https://www.rfc-editor.org/rfc/rfc9745), [RFC 8594 Sunset](https://www.rfc-editor.org/rfc/rfc8594) |
| API 설계 | [Google AIP](https://google.aip.dev/): [122](https://google.aip.dev/122) 자원 이름, [132](https://google.aip.dev/132) 목록, [136](https://google.aip.dev/136) 사용자 정의 메서드, [158](https://google.aip.dev/158) 쪽 나누기, [160](https://google.aip.dev/160) 필터 |
| 문서 | [OpenAPI 3.1](https://spec.openapis.org/oas/v3.1.0), [springdoc-openapi](https://springdoc.org/) |
| 보안 | [OWASP ASVS 5.0](https://owasp.org/www-project-application-security-verification-standard/), [OWASP CSRF Prevention Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Cross-Site_Request_Forgery_Prevention_Cheat_Sheet.html) |
| 추적 | [W3C Trace Context](https://www.w3.org/TR/trace-context/) |
