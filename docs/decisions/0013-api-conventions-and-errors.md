---
status: accepted(클라이언트 IP를 읽는 곳은 0025로 대체)
date: 2026-12-10
---

# API 규약: 경로 버전, 오류 형식, 입력 검증, 공개 캐시, 클라이언트 IP, 외부 호출 시간 제한

## 맥락과 문제

M3 PR B에서 API 명세서(설계 문서 `docs/design/api-specification.md`)의 공통 규약 1~7장을 코드로 옮긴다. 명세서는 "PR B 코드와 다르면 코드가 맞다"고 정했으므로, 옮기면서 정한 것과 명세서와 달라진 것을 남긴다.

## 결정

**경로와 버전**(Spring Framework 7 API 버전 기능)

- 앱의 모든 `@RestController`는 `/api/{version}` 아래에 놓인다(`PathMatchConfigurer.addPathPrefix`). 컨트롤러는 `/site-settings`처럼 나머지 경로만 적고, 매핑에 `version = "1"`을 단다.
- 버전은 두 번째 경로 조각(`v1`)에서 읽는다. `/api/v숫자`로 시작하지 않는 경로(Spring Security 로그인 경로, Actuator)는 버전을 읽지 않는다.
- 지원 버전은 코드에 적은 `1`뿐이다(매핑에서 자동으로 찾지 않음). 다른 버전은 400 `UNSUPPORTED_API_VERSION`, 버전 없는 `/api/…`는 404 `NOT_FOUND`.

**오류 형식**(RFC 9457, Spring `ResponseEntityExceptionHandler`)

- `ApiExceptionHandler`가 Spring MVC 표준 예외 처리를 그대로 쓰고, 응답 직전에 `type`, `title`, `code`, `traceId`, 입력 오류의 `errors`를 채운다. 오류 응답에는 `Cache-Control: no-store`를 붙인다.
- 코드 목록은 `ProblemCode` enum이 원본이다. 명세서 6.2에 더한 것: `UNSUPPORTED_API_VERSION`(400), `NOT_ACCEPTABLE`(406), `PAYLOAD_TOO_LARGE`(413).
- 업무 오류는 `ApiException(ProblemCode, detail)`을 던진다.
- 예상하지 못한 예외는 스택과 함께 오류 로그에 남기고, 응답에는 500 `INTERNAL`과 고정 문구만 준다(예외 이름·메시지·SQL을 넣지 않음).
- `spring.mvc.problemdetails.enabled`는 켜지 않는다. 이 속성은 앱에 `ResponseEntityExceptionHandler`가 없을 때만 Boot 기본 처리기를 올리는데, 우리 처리기가 그 역할을 한다.
- API는 정적 파일을 내주지 않으므로 `spring.web.resources.add-mappings: false`로 끈다. 없는 경로는 404 `NOT_FOUND`.

**입력 검증**(Bean Validation)

- 요청 본문(`@Valid`), 경로·쿼리 매개변수의 제약(Spring MVC 내장 메서드 검증) 모두 400 `VALIDATION_FAILED`와 `errors[]`로 답한다. 빠진 필수 매개변수도 같다(`REQUIRED`).
- `errors[].field`는 요청 JSON 경로(`items[0].name`), `errors[].code`는 제약 종류다: `REQUIRED`(NotNull·NotBlank·NotEmpty), `SIZE`, `PATTERN`, `EMAIL`, `RANGE`(Min·Max·Positive 등), 그 밖은 애너테이션 이름을 대문자 snake_case로.
- 형식이 틀린 값(숫자 자리에 글자)과 깨진 JSON은 400 `MALFORMED_REQUEST`.

**공개 읽기 캐시**(명세서 4.3): `PublicCache`가 `Cache-Control: max-age=0, public, s-maxage=300`과 **강한 ETag**(응답 JSON의 SHA-256)를 붙이고, `If-None-Match`가 맞으면 304로 답한다. 내용이 같으면 ETag도 같고, 배포로 응답 모양이 바뀌면 ETag도 바뀐다.

**견본 API** `GET /api/v1/site-settings`: `site_settings`에서 코드의 공개 허용 키(`maintenance`)만 읽고, 값은 공개 형식(record)의 필드로만 옮겨 담는다. DB 값에 다른 필드가 있거나 형식이 틀려도 밖으로 나가지 않는다(형식이 틀리면 `null`과 오류 로그).

**클라이언트 IP**: `ClientIpResolver` 하나가 정한다. 읽는 곳은 `matfollow.client-ip.source`다.

- `remote-address`(로컬·시험 기본), `firebase-hosting`(`X-Fah-Client-Ip`, preview·prod), `load-balancer`(`X-Forwarded-For` 끝에서 두 번째 값).
  - AWS로 옮기며([0025](0025-hosting-on-aws.md)) `remote-address`와 `cloudfront`(`CloudFront-Viewer-Address`의 "IP:포트"에서 IP, preview·prod) 둘만 남겼다.
- 값은 IP 글자로만 읽고(`InetAddress.ofLiteral`, DNS 조회 없음) 읽을 수 없으면 비운다.
- Tomcat의 `server.forward-headers-strategy`(RemoteIpValve)는 쓰지 않는다. 이유: 앞단마다 믿을 값이 달라(Firebase는 `X-Forwarded-For`에 자기 주소를 섞음) 한 함수에서 규칙을 명시하는 편이 검증하기 쉽다.

**외부 HTTP 시간 제한**: Spring Boot 표준 `spring.http.clients.*`로 모든 자동 구성 클라이언트(RestClient 등)에 연결 2초, 읽기 5초, 리다이렉트 따라가지 않기를 건다. 결정 기록 0011의 `matfollow.http.*`는 같은 일을 하는 표준 속성이 있어 없앴다.

**MyBatis**: 매퍼 XML은 `src/main/resources/mapper/<모듈>/`에 둔다. 세션 캐시는 문장 단위(`local-cache-scope: statement`)로 써서, 같은 트랜잭션에서 다른 경로가 바꾼 값을 옛 결과로 돌려주지 않게 한다.

### 미룬 것

- `If-Match`·412·428(명세서 5장)은 첫 수정 API(M4 이후)와 함께 만든다.
- 요청 본문 64KB 제한(413), `X-Content-Type-Options`, CSRF·세션 규칙은 Spring Security를 넣는 M4에서 한다.
- DB 제약 위반을 업무 코드로 바꾸는 규칙(명세서 6.3 끝)은 첫 쓰기 API와 함께 만든다.

### 결과

- 좋은 점: 모든 오류가 같은 형식이고, 화면과 시험이 `code`에 기댈 수 있다. 공개 응답은 CDN 캐시와 304로 DB 부하를 줄인다.
- 나쁜 점: Spring 기본 `detail` 문구(영어)가 그대로 나가는 오류가 있다. 화면은 `code`로 문구를 고르므로 영향은 없다.

### 확인 방법

- `ApiErrorResponseTests`(경로 버전, 오류 코드, 입력 오류 목록, traceId, 내부 정보 숨김), `SiteSettingsApiTests`, `SiteSettingMapperTests`, `ClientIpResolverTests`, `OutboundHttpClientSettingsTests`(느린 서버에 5초에서 끊김)가 CI에서 돈다.
- 로컬 DB로 jar를 띄워 `/api/v1/site-settings` 200·304, `/api/v2/…` 400, `/api/site-settings` 404를 확인했다.
