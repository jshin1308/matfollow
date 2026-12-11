---
status: accepted
date: 2026-12-10
---

# 모노레포와 기술 스택

## 맥락과 문제

맛팔로우는 프로토타입을 이어받지 않고 새로 만든다. 개발 1인·운영 2인으로 시작해 둘 다 늘어날 것을 전제로, 빠르게 설계·장애 대응할 수 있는 스택과 저장소 구조가 필요하다.

## 고려한 선택지

- 한 저장소(모노레포): `api/`(Spring), `web/`(Nuxt)
- 웹과 API 저장소 분리

## 결정

고른 것: 모노레포와 아래 스택. 이유: 마이그레이션·매퍼·API·OpenAPI 문서·화면 타입이 한 PR에 들어가야 계약이 어긋나지 않는다. 팀이 늘면 CODEOWNERS로 폴더별 담당을 나누고, 필요하면 `web/`을 떼어 낸다.

| 층 | 선택 |
| --- | --- |
| 웹 | Nuxt 4(Vue 3, 서버 렌더링), TypeScript strict |
| API | Spring Boot 4.2 + Java 25(4.2는 2026-11-19 출시, 무료 지원 2027년 12월까지) |
| 빌드 | Maven(부모 POM 아래 `api` 모듈), Maven Wrapper로 버전 고정. 화면은 npm 하나 |
| 패키지 구조 | 메인 클래스는 `com.matfollow`, 그 아래 기능별 모듈(`shared`·`place`·`content`·`operation`, Phase 2에 `review`·`member`). 경계는 Spring Modulith 시험으로 막는다 |
| 시험 | JUnit + Testcontainers(PostGIS), Vitest, Playwright |

각 폴더는 그 도구의 공식 표준 구조를 따른다(Maven 표준 디렉터리, Nuxt 4 디렉터리 구조, Flyway 기본 위치, `.github/`).

정기 작업용 `jobs/` 모듈은 처음 계획에 있었지만 두지 않는다. 정기 작업은 API 안의 예약 작업으로 돌린다([0005](0005-hosting-on-aws.md)).

### 결과

- 좋은 점: 익숙한 Vue·Spring이라 설계와 장애 대응이 빠르다. 한 PR로 전 층을 바꾼다.
- 나쁜 점: 폴더별 읽기 권한을 나눌 수 없다. CI가 바뀐 폴더만 돌도록 경로 조건을 관리해야 한다.

### 확인 방법

- CI의 경로 조건(`.github/workflows/ci.yml`의 `changes` 작업).
- 부모 POM의 enforcer가 Java 25 미만 빌드를 막는다.
