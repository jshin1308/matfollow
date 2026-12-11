# 결정 기록

맛팔로우의 기술·제품 결정은 이 폴더에 한 건씩 [MADR](https://adr.github.io/madr/) 형식으로 남긴다.
README·CLAUDE.md·코드 주석은 같은 사실을 다시 쓰지 않고 이 기록의 번호를 가리킨다.

- 새 결정: `adr-template.md`를 복사해 `NNNN-짧은-제목.md`로 만든다. 번호는 이어서 붙인다.
- 결정을 바꿀 때: 기존 기록은 지우지 않고 상태를 `superseded by NNNN`으로 바꾼 뒤 새 기록을 쓴다.
- 0001~0006은 설계 문서 "맛팔로우 처음부터 다시 만들기 설계"(2026-12-10)의 결정을 옮긴 첫 기록이다.

| 번호 | 제목 | 상태 |
| --- | --- | --- |
| [0001](0001-record-decisions-with-madr.md) | 결정 기록을 MADR로 남긴다 | accepted |
| [0002](0002-monorepo-and-stack.md) | 모노레포와 기술 스택(Nuxt 4, Spring Boot 4.2, Java 25, Maven) | accepted(`jobs/` 모듈은 0027로 없앰) |
| [0003](0003-database-and-data-access.md) | DB와 데이터 접근(Cloud SQL PostgreSQL 18 + PostGIS 3.6, Flyway, MyBatis) | accepted(DB 호스팅은 0025로 대체) |
| [0004](0004-authentication.md) | 로그인은 Spring Security가 직접 한다 | accepted |
| [0005](0005-hosting-on-google-cloud.md) | Google Cloud 서울의 Cloud Run 한 서비스로 배포한다 | superseded by [0025](0025-hosting-on-aws.md) |
| [0006](0006-branch-commit-and-dependency-rules.md) | 브랜치·커밋·의존성 규칙 | accepted(일부 0009로 대체) |
| [0007](0007-code-format-and-ci-gates.md) | 코드 형식과 CI 관문(M1) | accepted |
| [0008](0008-database-roles-and-local-db.md) | DB 역할 나누기와 로컬·시험 DB | accepted |
| [0009](0009-squash-merge-and-english-commits.md) | 스쿼시 합치기와 영어 커밋 메시지 | accepted |
| [0010](0010-phase1-schema-migration.md) | Phase 1 스키마를 Flyway로 옮길 때 정한 것 | accepted |
| [0011](0011-api-modules-and-operations-baseline.md) | API 모듈 경계와 운영 기본기(설정·로그·추적·상태 확인) | accepted(일부 0013·0025로 대체) |
| [0012](0012-track-defects-in-github-issues.md) | 결함은 GitHub Issues에 양식과 라벨로 기록한다 | accepted |
| [0013](0013-api-conventions-and-errors.md) | API 규약: 경로 버전, 오류 형식, 입력 검증, 공개 캐시, 클라이언트 IP, 외부 호출 시간 제한 | accepted(클라이언트 IP를 읽는 곳은 0025로 대체) |
| [0014](0014-openapi-contract-and-web-types.md) | API 계약: 코드에서 만든 OpenAPI 3.1 문서를 커밋하고 CI가 깨지는 변경을 막는다 | accepted |
| [0015](0015-pre-launch-schema-gap-fixes.md) | 오픈 전 스키마 빈틈: 새 마이그레이션 하나로 고치고, 일부는 지금대로 둔다 | accepted |
| [0016](0016-common-code-seeds-and-setting-shapes.md) | 공통 코드 처음 값과 운영 설정 키의 값 형식 | accepted |
| [0017](0017-admin-ids-uptime-target-and-deploy-migrations.md) | 운영 API 식별자, 가용성 검사 대상, 배포된 API의 마이그레이션 끄기 | accepted |
| [0018](0018-backup-scope-includes-passkeys.md) | 매일 별도 백업은 운영자 패스키와 확장을 담고, 로그인 세션 데이터만 뺀다 | accepted |
| [0019](0019-operator-login-and-session.md) | 운영자 로그인과 세션: 카카오·Google OIDC, 서버 세션, 기본 거부 | accepted(만료 세션 정리는 0027로 대체) |
| [0020](0020-passkey-second-factor.md) | 운영자 패스키 2단계 인증: Spring Security 다요소, 첫 패스키 예외, 등록은 운영 API로 | accepted |
| [0021](0021-operator-permission-checks.md) | 운영 API 권한 검사: 메서드 보안 주석, 요청마다 DB, 시험표로 빠짐 막기 | accepted |
| [0022](0022-operator-invitation-links.md) | 운영자 등록은 1회용 초대 링크로, 로그인 없는 쓰기는 화면 출처로 확인 | accepted |
| [0023](0023-operator-admin-commands-and-passkey-reset.md) | 첫 소유자와 패스키 초기화는 API 이미지의 일회용 관리 명령으로, 복구 알림은 운영 알림 주소로 | accepted |
| [0024](0024-admin-login-screens.md) | 관리자 로그인 화면: 브라우저 전용 화면, Nitro 프록시, 계약에서 만든 타입, 가상 인증기 E2E | accepted |
| [0025](0025-hosting-on-aws.md) | AWS 서울 리전의 ECS Fargate 작업 하나(Nuxt + Spring)로 배포한다 | accepted(오픈 전은 0027로 대체, 키운 뒤 목표 구성) |
| [0026](0026-container-images.md) | 웹·API 컨테이너 이미지: 저장소 안의 Dockerfile, 다단계 빌드, AOT 캐시, Compose 연기 시험 | accepted |
| [0027](0027-single-ec2-before-launch.md) | 오픈 전에는 EC2 한 대에 Docker Compose로 배포하고, 기능을 인프라보다 먼저 만든다 | accepted |
| [0028](0028-login-rate-limit.md) | 로그인 요청 제한: 서버 메모리의 IP별 고정 창, 새 라이브러리 없이 | accepted |
