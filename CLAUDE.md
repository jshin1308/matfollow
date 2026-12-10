# CLAUDE.md

이 저장소에서 AI와 함께 개발할 때의 지침입니다. 결정 내용은 다시 쓰지 않고 [`docs/decisions/`](docs/decisions/README.md)를 가리킵니다. 결정과 이 파일이 어긋나면 결정 기록이 맞습니다.

## 먼저 할 일

- 작업 전에 계획(목표, 범위, 단계, 확인 방법)을 세워 보여 준다.
- 라이브러리·프레임워크 API는 기억에 기대지 말고 프로젝트 버전의 공식 문서를 확인한다(Spring Boot 4.2, Spring Security 7, Nuxt 4, MyBatis, Flyway, Testcontainers).
- 시험부터 쓰고(실패 확인) 구현한다.

## 명령

- API 전체 검사: `./mvnw verify` (Docker 필요. Spotless 형식 검사와 Testcontainers 시험 포함)
- Java 형식 맞추기: `./mvnw spotless:apply`
- API 계약 문서(`api/openapi/openapi.json`) 갱신: `./mvnw -pl api test -Dtest=OpenApiDocumentTests -Dopenapi.update=true`. API를 바꾸면 함께 커밋한다. 깨지는 변경은 CI(oasdiff)가 막는다: [0014](docs/decisions/0014-openapi-contract-and-web-types.md).
- 웹(`web/`): `npm run format:check`, `npm run lint`, `npm run typecheck`, `npm run build`. API 계약을 바꾸면 `npm run api:types`로 웹 타입도 갱신해 커밋한다. 관리자 로그인 E2E: `npm run test:e2e`(Docker 필요)

PR을 올리기 전에 바꾼 쪽의 위 명령이 모두 통과해야 한다.

## 규칙(근거는 결정 기록)

- 스택과 폴더 구조: [0002](docs/decisions/0002-monorepo-and-stack.md). 각 폴더는 그 도구의 공식 표준 구조를 따른다.
- DB: 앱 표는 `app` 스키마, 스키마 원본은 Flyway SQL, MyBatis는 `#{}`만 쓰고 `${}` 금지, 모든 매퍼 쿼리에 PostGIS 컨테이너 시험: [0003](docs/decisions/0003-database-and-data-access.md).
- DB 역할: 표는 마이그레이션 역할이 소유하고 API는 실행 역할로 붙는다. 새 표에는 실행 역할 권한을 마이그레이션에서 준다: [0008](docs/decisions/0008-database-roles-and-local-db.md).
- 로그인·세션: [0004](docs/decisions/0004-authentication.md).
- 브랜치·PR·의존성: [0006](docs/decisions/0006-branch-commit-and-dependency-rules.md).
- 브랜치는 깔끔하게: PR마다 최신 `main`에서 새 브랜치를 만들고, 합친 브랜치는 바로 지운다(저장소가 합칠 때 자동 삭제). 원격에는 `main`과 열린 PR의 브랜치만 둔다. 합친 PR의 브랜치에 커밋을 더 쌓지 않는다.
- 커밋 메시지·PR 제목·PR 본문은 영어(Conventional Commits), 합치기는 스쿼시만: [0009](docs/decisions/0009-squash-merge-and-english-commits.md). 문서·주석·화면 문구는 한국어.
- 형식·린트·CI: [0007](docs/decisions/0007-code-format-and-ci-gates.md). 웹에서 `v-html` 금지.
- 비밀 값은 저장소에 두지 않는다. `.env`는 커밋하지 않고 `.env.example`에 이름과 설명만 적는다.
- 새 결정을 내리면 `docs/decisions/`에 기록을 하나 더한다.
- 기능의 범위와 수용 기준은 [요구사항 명세서](docs/planning/software-requirements-specification.md)의 번호(FR·NFR), 운영 규칙과 숫자 기준은 [서비스 정책서](docs/planning/service-policy.md)의 번호(POL)를 따른다. 화면·문서 용어는 [용어집](docs/glossary.md)을 쓴다.
- 환경 변수·배포·운영 절차를 바꾸면 [배포 가이드](docs/ops/deployment-guide.md)·[운영 매뉴얼](docs/ops/operations-manual.md)과 `docs/runbooks/`를 같은 PR에서 고친다.
