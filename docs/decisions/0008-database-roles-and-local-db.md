---
status: accepted
date: 2026-12-10
---

# DB 역할 나누기와 로컬·시험 DB

## 맥락과 문제

API가 표를 소유한 역할로 DB에 붙으면, SQL 주입 같은 사고 하나로 표 구조까지 바뀌거나 지워질 수 있다. 개발 1단계 계획(M2)은 마이그레이션용 역할과 실행용 역할을 나누고, 권한(`GRANT`)은 마이그레이션 안에서 관리하기로 했다. 운영 DB(Cloud SQL)에서는 역할을 IAM DB 사용자로 만들기 때문에, 역할을 누가 만드는지도 정해야 한다.

## 고려한 선택지

- 역할 만들기는 마이그레이션 밖(로컬 초기화 스크립트, 시험 컨테이너, 운영은 `infra/`)에서 하고, 마이그레이션은 `GRANT`만 한다.
- 마이그레이션 안에서 `create role`까지 한다.
- 역할을 하나만 쓴다.

## 결정

고른 것: "역할 만들기는 밖에서, GRANT는 마이그레이션에서". 이유: Cloud SQL의 IAM DB 사용자는 SQL이 아니라 Cloud SQL 설정으로 만들어진다. 비밀번호가 있는 `create role`이 마이그레이션 기록에 남지 않는다.

| 역할 | 하는 일 | 로컬·시험 | 운영 |
| --- | --- | --- | --- |
| 마이그레이션 역할 | `app` 스키마와 모든 표를 소유하고 Flyway를 실행한다 | 컨테이너 기본 사용자(compose는 `matfollow_owner`) | M6에서 배포 서비스 계정의 IAM 사용자 |
| 실행 역할 | API가 쓴다. 마이그레이션이 `GRANT`한 권한만 갖는다 | `matfollow_app`(`infra/local/initdb/01-roles.sql`) | M6에서 `api` 서비스 계정의 IAM 사용자 |

- 마이그레이션 SQL은 실행 역할 이름을 Flyway 자리표시자 `${app_role}`로 쓴다(`spring.flyway.placeholders.app_role`).
- `app` 스키마와 기록 표 `app.flyway_schema_history`는 Flyway가 만든다(`spring.flyway.schemas: app`).
- 확장(PostGIS, pg_trgm)은 Cloud SQL 기본 위치인 `public`에 둔다. PostgreSQL 15부터 `public`에는 일반 역할의 만들기 권한이 없다.
- 로컬 DB는 `compose.yaml`(`postgis/postgis:18-3.6`)이고, `local` 프로필에서 API는 실행 역할로, Flyway는 마이그레이션 역할로 붙는다. 로컬 비밀번호는 컨테이너 밖에서 쓰지 않는 값이라 저장소에 둔다.
- 시험 DB는 Testcontainers로 같은 이미지와 같은 역할 스크립트를 쓴다. 같은 설정의 시험은 Spring 시험 컨텍스트 캐시로 컨테이너 하나를 함께 쓴다. Testcontainers의 재사용 기능(`withReuse`)은 개발자 PC 설정이 필요하고 CI에서는 쓰지 않아 켜지 않는다.

### 결과

- 좋은 점: API가 뚫려도 표 구조를 바꿀 수 없다. 운영으로 갈 때 마이그레이션 SQL을 고치지 않는다.
- 나쁜 점: 새 표를 만들 때마다 실행 역할에 줄 권한을 따로 적어야 한다(빠뜨리면 시험이 실패한다).

### 확인 방법

- `AppRolePrivilegeTests`: 실행 역할이 `app`·`public` 스키마에 표를 만들 수 없다.
- PR B부터: 표마다 실행 역할의 권한을 확인하는 시험.
