---
status: accepted
date: 2026-12-10
---

# API 모듈 경계와 운영 기본기(설정·로그·추적·상태 확인)

## 맥락과 문제

M3에서 API의 공통 틀을 세운다. 기능이 늘어도 코드가 한 덩어리로 엉키지 않게 모듈 경계를 시험으로 지키고, 배포 전에 운영에 필요한 설정 검증, 로그, 요청 추적, 상태 확인을 갖춰야 한다.

## 고려한 선택지

- 모듈 경계: Spring Modulith 검사 / ArchUnit 규칙을 직접 작성 / 규칙 없음(코드 리뷰로만)
- 추적: Micrometer Tracing + OpenTelemetry 브리지 / `spring-boot-starter-opentelemetry`(OTLP 내보내기 포함) / 추적 없이 요청 ID만
- 로그 형식: Spring Boot 구조화 로그의 내장 형식(ECS·Logstash) / 형식을 직접 구현 / 로그백 JSON 인코더 라이브러리 추가

## 결정

**모듈**: `com.matfollow` 아래 `shared`(공통), `place`(장소), `content`(콘텐츠), `operation`(운영) 네 모듈. 각 `package-info.java`에 `@ApplicationModule`로 선언하고 `ModularityTests`가 `ApplicationModules.verify()`로 경계를 검사한다. 이유: Spring Modulith가 Spring Boot의 공식 모듈 검사 도구이고, 규칙(다른 모듈의 하위 패키지 사용 금지, 순환 금지)을 직접 짤 필요가 없다.

- `shared`는 열린 모듈(`Type.OPEN`)로 두어 다른 모듈이 하위 패키지(`shared.config`, `shared.logging` 등)까지 쓸 수 있다.
- 검사가 실제로 위반을 잡는지는 시험 전용 견본(`modularityfixture`)으로 확인한다.
- 모듈 사이 허용 의존(`allowedDependencies`)은 실제 코드가 생길 때 정한다.

**설정**: 앱 설정은 `matfollow.*` 하나의 `MatfollowProperties`(record)로 묶고 `@Validated`로 시작할 때 검사한다. 값이 틀리면 앱이 뜨지 않는다. 기본값은 코드(`@DefaultValue`)에 둔다.

- 외부 HTTP 시간 제한: 연결 2초, 읽기 5초(1ms~30초만 허용). 0013에서 Spring Boot 표준 `spring.http.clients.*`로 옮겼다.

**프로필**: `local`(로컬 DB)과 `prod`. `prod`는 `server.address: 127.0.0.1`(같은 네트워크 공간의 웹 컨테이너만 부른다, [0005](0005-hosting-on-aws.md))과 JSON 로그를 켠다.

**로그**: `prod` 프로필은 Spring Boot 내장 ECS(Elastic Common Schema) 형식의 한 줄 JSON을 표준 출력에 쓴다(`logging.structured.format.console: ecs`, [Spring Boot 구조화 로그](https://docs.spring.io/spring-boot/reference/features/logging.html#features.logging.structured)). MDC의 `traceId`·`spanId`가 필드로 들어간다. 이유: 새 라이브러리와 우리 형식 코드 없이 CloudWatch Logs에서 필드로 검색할 수 있다.

- traceId·spanId는 W3C 형식(소문자 16진수 32자·16자)일 때만 쓴다.

**추적**: `spring-boot-micrometer-tracing-opentelemetry` + `micrometer-tracing-bridge-otel`. 들어온 요청의 W3C `traceparent`를 이어 쓰고, 없으면 새 traceId를 만들어 로그(MDC)에 넣는다. 내보내기(OTLP)는 M6에서 더한다. 이유: 지금은 로그와 추적 ID를 잇는 것만 필요하고, 내보내기 설정 없이 OTLP 내보내기를 넣으면 쓰지 않는 연결 시도가 생긴다.

**상태 확인**: Actuator는 `health`만 연다. `/actuator/health/liveness`, `/actuator/health/readiness`(DB 포함)를 쓰고 상세 내용은 보여 주지 않는다.

### 결과

- 좋은 점: 모듈 경계 위반, 잘못된 설정, 잘못된 로그 형식이 시험과 시작 단계에서 바로 드러난다.
- 나쁜 점: 모듈 검사 시험이 빌드 시간을 조금 늘린다.

### 확인 방법

- `ModularityTests`, `MatfollowPropertiesTests`, `ProfileConfigTests`, `CloudLoggingJsonFormatterTests`, `OperationalEndpointsTests`(실제 HTTP로 traceparent 전파와 상태 확인 노출 범위)가 CI에서 돈다.
- `ProfileConfigTests`가 `prod` 프로필의 로그 형식과 127.0.0.1 주소를 확인한다.
