# CLAUDE.md

이 저장소에서 AI와 함께 개발할 때의 지침입니다. 기획·설계·결정 기록·운영 문서는 저장소에 두지 않고 구글 드라이브에서 관리합니다. 아래 규칙은 그 결정 기록의 요점이며, 괄호 속 네 자리 번호가 근거 결정 기록입니다. 결정과 이 파일이 어긋나면 결정 기록이 맞습니다. 드라이브 문서를 볼 수 없으면 이 파일의 규칙을 따르고, 결정이 필요한 일은 사람에게 묻습니다.

## 먼저 할 일

- 작업 전에 계획(목표, 범위, 단계, 확인 방법)을 세워 보여 준다.
- 라이브러리·프레임워크 API는 기억에 기대지 말고 프로젝트 버전의 공식 문서를 확인한다(Spring Boot 4.2, Spring Security 7, Nuxt 4, MyBatis, Flyway, Testcontainers).
- 시험부터 쓰고(실패 확인) 구현한다.

## 명령

- API 전체 검사: `./mvnw verify` (Docker 필요. Spotless 형식 검사와 Testcontainers 시험 포함)
- Java 형식 맞추기: `./mvnw spotless:apply`
- API 계약 문서(`api/openapi/openapi.json`) 갱신: `./mvnw -pl api test -Dtest=OpenApiDocumentTests -Dopenapi.update=true`. API를 바꾸면 함께 커밋한다. 깨지는 변경은 CI(oasdiff)가 막는다(0014).
- 웹(`web/`): `npm run format:check`, `npm run lint`, `npm run typecheck`, `npm run test:unit`, `npm run build`. API 계약을 바꾸면 `npm run api:types`로 웹 타입도 갱신해 커밋한다. 관리자 로그인 E2E: `npm run test:e2e`(Docker 필요)
- 바탕 지도 묶음(0033): `infra/map/build-bundle.sh <Protomaps 빌드 날짜>`로 만들고 `infra/map/upload.sh`로 S3에 올린다.

PR을 올리기 전에 바꾼 쪽의 위 명령이 모두 통과해야 한다.

## 규칙

- 스택: Nuxt 4(TypeScript strict) 웹, Spring Boot 4.2 + Java 25 API, Maven(부모 POM 아래 `api` 모듈), 모노레포. 각 폴더는 그 도구의 공식 표준 구조를 따른다. 패키지는 `com.matfollow` 아래 기능별 모듈이고 경계는 Spring Modulith 시험으로 막는다(0002).
- DB: 앱 표는 `app` 스키마, 스키마 원본은 Flyway SQL, MyBatis는 `#{}`만 쓰고 `${}` 금지, 모든 매퍼 쿼리에 PostGIS 컨테이너 시험(0003).
- DB 역할: 표는 마이그레이션 역할이 소유하고 API는 실행 역할로 붙는다. 새 표에는 실행 역할 권한을 마이그레이션에서 준다(0008).
- 로그인·세션: Spring Security 7, 카카오·Google 로그인 + 패스키 2단계 인증, 처음 보는 계정은 거부, Spring Session JDBC 서버 세션(쿠키 `__session`, HttpOnly·Secure·SameSite=Lax)(0004, 0019~0023).
- 브랜치: GitHub flow. `main`은 보호하고 `feat/…`·`fix/…`·`chore/…` 같은 짧은 브랜치에서 일한다. PR마다 최신 `main`에서 새 브랜치를 만들고, 합친 브랜치는 바로 지운다(저장소가 합칠 때 자동 삭제). 원격에는 `main`과 열린 PR의 브랜치만 둔다. 합친 PR의 브랜치에 커밋을 더 쌓지 않는다(0006).
- 의존성: 호환이 확인된 최신 안정 버전만(마일스톤·RC·베타 금지). Spring Boot가 관리하는 라이브러리는 버전을 적지 않는다. 리팩터링·동작 변경·의존성 변경은 PR을 나눈다(0006).
- 커밋 메시지·PR 제목·PR 본문은 영어(Conventional Commits), 합치기는 스쿼시만(0009). 주석·화면 문구는 한국어.
- 형식·린트·CI: Java는 Spotless(Google Java Format), 웹은 Prettier와 `@nuxt/eslint`. 웹에서 `v-html` 금지. 외부 액션은 커밋 SHA로 고정한다(0007).
- 비밀 값은 저장소에 두지 않는다. `.env`는 커밋하지 않고 `.env.example`에 이름과 설명만 적는다.
- 문서(`docs/`)는 저장소에 다시 넣지 않는다(`.gitignore`가 막는다). 서버 주소·계정 번호·백업 위치·관리 경로 같은 운영 정보는 코드 주석이나 PR 본문에도 쓰지 않는다.
- 새 결정을 내리거나 환경 변수·배포·운영 절차를 바꾸면, PR 본문에 드라이브 문서(결정 기록, 배포 가이드, 운영 매뉴얼, 대응 안내서)에서 고칠 곳을 적어 사람에게 알린다.
- 기능의 범위와 수용 기준은 요구사항 명세서의 번호(FR·NFR), 운영 규칙과 숫자 기준은 서비스 정책서의 번호(POL)를 따른다. 코드 주석에는 이 번호를 그대로 쓴다.
