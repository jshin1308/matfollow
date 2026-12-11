---
status: accepted
date: 2026-12-10
---

# 코드 형식과 CI 관문(M1)

## 맥락과 문제

설계는 "규칙은 사람이 아니라 도구가 CI에서 막는다"고 정했고, 형식 검사·린트·타입·시험·비밀 값 검사 순서를 정했다. 설계가 "1단계에서 정한다"고 남긴 도구와, 개발 1단계 계획과 다르게 정한 점을 기록한다.

## 결정

| 관문 | 도구 | 근거 |
| --- | --- | --- |
| Java 형식 | Spotless Maven 플러그인 + Google Java Format 2.0.0(GOOGLE 스타일), POM은 sortPom | Java는 공식 형식 표준이 없어 공개·관리되는 Google Java Style을 쓴다(설계 결정). `spotless:check`를 `validate` 단계에 묶어 `./mvnw verify`가 시험보다 형식을 먼저 검사하고, 로컬과 CI가 같은 명령을 쓴다 |
| 웹 형식 | Prettier | 설계 결정 |
| 웹 린트 | `@nuxt/eslint`(eslint-plugin-vue recommended 포함) + `vue/no-v-html` 오류 + `eslint-config-prettier` | Nuxt 공식 ESLint 모듈. `v-html`은 XSS 위험이라 막는다. 스타일 규칙은 Prettier에 맡긴다 |
| 타입 | `nuxt typecheck`(vue-tsc, TypeScript 6, strict), Java 컴파일 | Nuxt 문서가 타입 검사에 TypeScript 6을 요구한다. Dependabot이 TypeScript 메이저 갱신을 올리지 않게 막아 두었다 |
| 시험 | JUnit 6 + Testcontainers(`postgis/postgis:18-3.6`) | 운영과 같은 이미지 |
| 비밀 값 | gitleaks 8.30.1 실행 파일(체크섬 고정)로 저장소 전체 기록 검사 | 외부 액션 대신 공식 배포 파일을 SHA-256으로 확인해 써서 신뢰할 대상을 줄인다. Dependabot이 갱신하지 않으므로 버전과 체크섬은 분기마다 손으로 올린다 |

CI 공통 규칙:

- PR에서는 바뀐 폴더의 작업만 돈다(`dorny/paths-filter`). `main` 푸시와 머지 큐(`merge_group`)에서는 모든 작업을 돌린다. 비밀 값 검사는 항상 돈다.
- 워크플로 기본 권한은 `contents: read`. 외부 액션은 모두 커밋 SHA로 고정하고 옆에 버전을 적는다.
- 브랜치 보호의 필수 검사는 마지막 `CI 통과` 작업 하나다. 건너뛴 작업은 통과로, 실패·취소는 실패로 본다. 경로 조건으로 작업이 건너뛰어져도 PR이 막히지 않게 하기 위해서다.

개발 1단계 계획과 다르게 정한 점:

- MyBatis Spring Boot Starter는 계획의 4.0.x 대신 4.1.0을 쓴다. 4.1.0은 Spring Boot 4.1을 기준으로 만든 최신 안정판이고, Spring Boot 4.2.0에서 도는지는 `MatfollowApiApplicationTests`로 확인했다.
- Java 버전은 Maven 툴체인 대신 컴파일 대상 `release 25`, maven-enforcer의 `requireJavaVersion [25,)`(25 이상의 JDK로 빌드), CI의 `setup-java`(Temurin 25)로 맞춘다. 툴체인은 개발자 PC마다 `toolchains.xml`이 있어야 해서 시작 비용이 크다.
- Maven Wrapper는 Maven 3.10.3(2026-12-11 기준 최신)을 쓰고, 내려받은 파일을 SHA-256으로 확인한다.
- 시험 DB 이미지는 `postgis/postgis:18-3.6` 태그를 쓰고 digest로 고정하지 않는다. 18.x·3.6.x 패치를 따라가기 위해서이고, 시험이 메이저·마이너 버전을 확인한다.

### 결과

- 좋은 점: 형식이 틀린 PR은 CI가 막는다. 로컬에서 `./mvnw verify` 하나로 CI와 같은 검사를 한다.
- 나쁜 점: 시험에 Docker가 필요하다.

### 확인 방법

- CI의 `api`·`web`·`secrets` 작업과 `CI 통과` 필수 검사.
