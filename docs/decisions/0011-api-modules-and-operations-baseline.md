---
status: accepted(외부 HTTP 시간 제한은 0013, 로그 형식과 gcp-project-id는 0025로 대체)
date: 2026-12-10
---

# API 모듈 경계와 운영 기본기(설정·로그·추적·상태 확인)

> 호스팅을 AWS로 옮기며([0025](0025-hosting-on-aws.md)) Cloud Logging 형식(`CloudLoggingJsonFormatter`)과 `matfollow.observability.gcp-project-id`를 없애고 Spring Boot 내장 ECS 로그 형식을 쓴다. 모듈 경계·설정 검증·추적·상태 확인은 이 기록대로다.

## 맥락과 문제

M3에서 API의 공통 틀을 세운다. 기능이 늘어도 코드가 한 덩어리로 엉키지 않게 모듈 경계를 시험으로 지키고, 배포 전에 운영에 필요한 설정 검증, 로그, 요청 추적, 상태 확인을 갖춰야 한다.

## 고려한 선택지

- 모듈 경계: Spring Modulith 검사 / ArchUnit 규칙을 직접 작성 / 규칙 없음(코드 리뷰로만)
- 추적: Micrometer Tracing + OpenTelemetry 브리지 / `spring-boot-starter-opentelemetry`(OTLP 내보내기 포함) / 추적 없이 요청 ID만
- 로그 형식: Spring Boot 구조화 로그에 Cloud Logging 형식을 직접 구현 / 내장 형식(ECS·Logstash) / 로그백 JSON 인코더 라이브러리 추가

## 결정

**모듈**: `com.matfollow` 아래 `shared`(공통), `place`(장소), `content`(콘텐츠), `operation`(운영) 네 모듈. 각 `package-info.java`에 `@ApplicationModule`로 선언하고 `ModularityTests`가 `ApplicationModules.verify()`로 경계를 검사한다. 이유: Spring Modulith가 Spring Boot의 공식 모듈 검사 도구이고, 규칙(다른 모듈의 하위 패키지 사용 금지, 순환 금지)을 직접 짤 필요가 없다.

- `shared`는 열린 모듈(`Type.OPEN`)로 두어 다른 모듈이 하위 패키지(`shared.config`, `shared.logging` 등)까지 쓸 수 있다.
- 검사가 실제로 위반을 잡는지는 시험 전용 견본(`modularityfixture`)으로 확인한다.
- 모듈 사이 허용 의존(`allowedDependencies`)은 실제 코드가 생길 때 정한다.

**설정**: 앱 설정은 `matfollow.*` 하나의 `MatfollowProperties`(record)로 묶고 `@Validated`로 시작할 때 검사한다. 값이 틀리면 앱이 뜨지 않는다. 기본값은 코드(`@DefaultValue`)에 둔다.

- 외부 HTTP 시간 제한: 연결 2초, 읽기 5초(1ms~30초만 허용). 0013에서 Spring Boot 표준 `spring.http.clients.*`로 옮겼다.
- `matfollow.observability.gcp-project-id`: 소문자 Google Cloud 프로젝트 ID 형식이거나 빈 값.

**프로필**: `local`(로컬 DB), `preview`, `prod`. 배포 프로필은 `server.address: 127.0.0.1`(Cloud Run 사이드카, 0005)과 Cloud Logging 형식 로그를 켠다. 프로젝트 ID는 `GOOGLE_CLOUD_PROJECT` 환경 변수에서 읽는다(배포 설정은 M6).

**로그**: `CloudLoggingJsonFormatter`(Spring Boot `StructuredLogFormatter`)가 한 줄 JSON으로 `time`, `severity`, `message`, `logger`, `thread`, `stack_trace`, `logging.googleapis.com/trace`, `logging.googleapis.com/spanId`를 쓴다. 이유: Cloud Run이 표준 출력 JSON의 이 필드를 읽어 심각도와 요청 추적을 묶어 보여 준다. 새 라이브러리 없이 Boot 내장 `JsonWriter`로 만든다.

- traceId·spanId는 W3C 형식(소문자 16진수 32자·16자)일 때만 쓴다.
- `logging.googleapis.com/trace_sampled`는 추적을 Cloud Trace로 내보내는 M6에서 더한다.

**추적**: `spring-boot-micrometer-tracing-opentelemetry` + `micrometer-tracing-bridge-otel`. 들어온 요청의 W3C `traceparent`를 이어 쓰고, 없으면 새 traceId를 만들어 로그(MDC)에 넣는다. 내보내기(OTLP)는 M6에서 더한다. 이유: 지금은 로그와 추적 ID를 잇는 것만 필요하고, 내보내기 설정 없이 OTLP 내보내기를 넣으면 쓰지 않는 연결 시도가 생긴다.

**상태 확인**: Actuator는 `health`만 연다. `/actuator/health/liveness`, `/actuator/health/readiness`(DB 포함)를 쓰고 상세 내용은 보여 주지 않는다.

### 결과

- 좋은 점: 모듈 경계 위반, 잘못된 설정, 잘못된 로그 형식이 시험과 시작 단계에서 바로 드러난다.
- 나쁜 점: 모듈 검사 시험이 빌드 시간을 조금 늘린다. Cloud Logging 형식은 우리 코드라 Boot 업그레이드 때 `StructuredLogFormatter` 변경을 따라가야 한다.

### 확인 방법

- `ModularityTests`, `MatfollowPropertiesTests`, `ProfileConfigTests`, `CloudLoggingJsonFormatterTests`, `OperationalEndpointsTests`(실제 HTTP로 traceparent 전파와 상태 확인 노출 범위)가 CI에서 돈다.
- `local,preview` 프로필로 jar를 띄워 JSON 로그에 `projects/<프로젝트>/traces/<traceId>`가 찍히고 127.0.0.1에서만 받는 것을 확인했다.
