# 맛팔로우(matfollow)

유튜버가 다녀간 맛집을 지도에서 찾고, 영상·길찾기·예약으로 잇는 서비스입니다.
기술 결정과 그 이유는 [`docs/decisions/`](docs/decisions/README.md)에, 서비스 기획·요구사항·정책은 [`docs/planning/`](docs/planning/README.md)에 있습니다.

## 시작하기

필요한 것:

- Java 25(예: Eclipse Temurin 25). Maven은 저장소의 `./mvnw`가 받아 씁니다.
- Node.js 24 LTS(`web/.nvmrc`), npm
- Docker(API 시험과 로컬 실행이 PostgreSQL 18 + PostGIS 3.6 컨테이너를 띄웁니다)

```bash
# API: 형식 검사 + 컴파일 + 시험
./mvnw verify

# 웹: 의존성 설치
cd web && npm ci
```

## 명령

| 하는 일 | 명령 |
| --- | --- |
| API 전체 검사(CI와 같음) | `./mvnw verify` |
| Java·POM 형식 맞추기 | `./mvnw spotless:apply` |
| 로컬 DB 띄우기 / 끄기(PostgreSQL 18 + PostGIS 3.6) | `docker compose up -d` / `docker compose down` |
| 웹·API·DB를 컨테이너 이미지로 함께 띄우기 / 끄기 | `docker compose --profile app up -d --build` 뒤 `http://localhost:3000` / `docker compose --profile app down` |
| 컨테이너 이미지 연기 시험(CI와 같음) | `infra/docker/smoke-test.sh` |
| API 로컬 실행(로컬 DB, 포트 8081) | `./mvnw -pl api spring-boot:run -Dspring-boot.run.profiles=local` |
| API 로컬 실행(DB 컨테이너를 따로 띄우지 않고) | `./mvnw -pl api spring-boot:test-run` |
| API 상태 확인 | `curl localhost:8081/actuator/health/readiness` |
| 견본 API | `curl localhost:8081/api/v1/site-settings` |
| API 계약 문서 갱신(API를 바꾼 뒤) | `./mvnw -pl api test -Dtest=OpenApiDocumentTests -Dopenapi.update=true` |
| 웹 개발 서버(API는 위의 `spring-boot:test-run`으로 함께 띄움) | `cd web && npm run dev` 뒤 `http://localhost:3000/admin`. 시험용 API로 띄우면 가짜 로그인 화면에 `local-owner`를 넣어 로컬 소유자로 들어온다. 이때 API를 `MATFOLLOW_LOGIN_BASEURL=http://localhost:3000`으로 띄운다 |
| API 계약에서 웹 타입 만들기 | `cd web && npm run api:types` |
| 관리자 로그인 E2E(API·웹을 함께 띄움, Docker 필요) | `cd web && npm run test:e2e`. 화면 사진은 `web/test-results/screens/` |
| 웹 형식 맞추기 / 검사 | `npm run format` / `npm run format:check` |
| 웹 린트 · 타입 검사 · 빌드 | `npm run lint` · `npm run typecheck` · `npm run build` |

## 폴더

```
.github/   CI(workflows/ci.yml), CODEOWNERS, dependabot.yml, PR 템플릿
compose.yaml  로컬 DB(app 프로필: 웹·API 컨테이너까지)
pom.xml    부모 POM(모듈: api), mvnw, .mvn/
api/       Spring Boot API(com.matfollow), Dockerfile. API 계약 문서는 api/openapi/openapi.json
           src/main/resources/db/migration/  Flyway 마이그레이션(스키마의 유일한 원본)
infra/     local/initdb/(로컬·시험 DB 역할 스크립트), docker/(이미지 연기 시험)
web/       Nuxt 4 웹, Dockerfile
docs/      decisions/(결정 기록), planning/(기획서·요구사항 명세서·정책서·백로그), ux/(정보 구조도·화면 설계서·사용자 플로우),
           design/(아키텍처·DB·API·상세 설계서), qa/(테스트 계획서·테스트 케이스 명세서·결함 보고서), glossary.md(용어집)
           ops/(배포 가이드·운영 매뉴얼), runbooks/(대응 안내서), incidents/(사후 기록)
```

## 배포

아직 없습니다. 관리자 입력 도구(개발 3단계)를 만든 뒤 AWS EC2 한 대 + Docker Compose + CloudFront로 붙입니다([0027](docs/decisions/0027-single-ec2-before-launch.md)). 트래픽과 데이터가 늘면 RDS·ECS로 옮깁니다([0025](docs/decisions/0025-hosting-on-aws.md)).

- 환경, 환경 변수, 빌드·배포·되돌리기: [배포 가이드](docs/ops/deployment-guide.md)
- 감시, 로그, 장애 대응, 백업·복구, 정기 점검: [운영 매뉴얼](docs/ops/operations-manual.md)
