---
status: accepted
date: 2026-12-10
---

# Phase 1 스키마를 Flyway로 옮길 때 정한 것

## 맥락과 문제

ERD v19의 DDL(dbml에서 자동 생성한 검토용 초안)을 Phase 1 범위(앱 표 35개)로 잘라 Flyway 마이그레이션으로 옮겼다. 초안에는 제약 이름이 없는 곳이 있었고, 설계 규약(공통 열, 생성 열, 좌표 타입)이 아직 반영되지 않았다. 옮기면서 정한 것을 남긴다.

## 결정

**파일 나누기**(모듈 경계대로): `base`, `search_key`, `codes_and_settings`(6), `users_and_admins`(6), `places`(7), `content`(9), `operation`(7), `auth_official`, `grants_and_seed`. 뒤 파일의 표를 가리키는 외래 키는 뒤 파일에서 건다.

**설계 규약 반영**

- 모든 제약과 인덱스에 이름을 붙인다. PostgreSQL 기본 규칙과 같은 `표_열_pkey|key|check|fkey`, 인덱스는 `표_열_idx`. PostgreSQL 18이 기록하는 NOT NULL 제약은 기본 이름(`표_열_not_null`)을 쓴다.
- 내부 번호는 `generated always as identity`(초안은 `by default`).
- 좌표는 `geography(Point, 4326)`(초안은 타입만 `geography`).
- `search_key`는 `app.search_key(name)`(소문자, 공백·기호 제거), `initials_key`는 `app.hangul_initials(app.search_key(name))`로 만드는 생성 열이다. 검색용 GIN(pg_trgm) 인덱스와 좌표 GiST 인덱스를 둔다.
- 공통 열:
  - 모든 표에 `created_at`을 둔다.
  - 고칠 수 있는 표에는 `updated_at`과 `app.set_updated_at` 트리거를 둔다. 쌓기만 하는 표(`admin_audit_logs`, `place_status_events`, `event_logs`)는 `updated_at`이 없다.
- "관리 표의 `created_by`·`updated_by`"는 운영자가 관리 화면에서 고치는 21개 표로 정했다: 가게·별칭·영업시간·외부 링크, 플랫폼·출연자·채널·프로그램·진행자·콘텐츠·출연·근거·메뉴, 공통 코드·라벨, 사이트 문서·설정, 메일 견본, 금칙어, 역할·역할 권한.
  - 이 열은 `users.id`를 가리킨다. v16에서 "처리자는 users.id"로 정했기 때문이다.
  - 값은 앱이 채운다. 정기 작업이 넣는 행은 비워 둘 수 있다.
  - 담당자 열이 따로 있는 표(`decided_by`, `approved_by`, `handled_by` 등)와 동기화 표에는 두지 않았다.
- 같은 열에 부분 고유 인덱스가 있는 일반 인덱스 세 개(`user_identities`, `visits`, `blocked_terms`)는 겹쳐서 뺐다. `places.license_mgmt_no`는 표 설명에 적힌 대로 `deleted_at is null` 부분 고유로 만들었다.
- `inquiries.review_id`는 Phase 2에 `reviews`와 함께 만든다.

**로그인 공식 표는 `auth` 스키마에 둔다**(개발 1단계 계획의 열린 질문, 권한 안 채택)

- Spring Session JDBC 4.2.0과 Spring Security WebAuthn 7.2.0의 공식 PostgreSQL 스키마를 그대로 옮겼다. 공식 스키마라서 `varchar`·시간대 없는 `timestamp`가 있는데, 이 표들만 예외로 둔다.
- 앱 표와 섞이지 않고, 세션 표를 스키마 단위로 별도 백업에서 뺄 수 있다.
- M4에서 라이브러리가 이 표를 찾도록 연결 설정(스키마 경로 또는 표 이름)을 한다.

**기본 데이터**: 역할 `owner`(소유자)와 `operator`(운영자)만 넣는다. 설계대로 권한 목록은 코드에 있고 소유자는 코드에서 모든 권한을 갖는다. 운영자의 권한 연결은 운영 API와 권한 이름이 생기는 M4에서 넣는다.

**실행 역할 권한**: 앱 표 33개에는 `select, insert, update, delete`를 준다. 쌓기만 하는 `admin_audit_logs`와 `place_status_events`에는 `select, insert`만 준다. `auth` 표 네 개에는 DML을 준다. Flyway 기록 표에는 아무 권한도 주지 않는다.

## 확인 방법

- `SchemaTests`: 표 35개, 미루는 표 없음, 공통 열과 트리거, identity, 좌표 타입, 제약 이름 규칙.
- `SmokeBehaviorTests`·`SmokeValueTests`: ERD 스모크 시험을 옮긴 것. 막히는 경우는 제약 이름으로 확인한다.
- `SearchKeyTests`, `AppRolePrivilegeTests`.

## 함께 찾은 것

ERD 도구의 `smoke-values.sql`은 정상 행 예시로 `place_hours`에 `11:00~02:00`을 `closes_next_day` 없이 넣었다. 이 행은 `place_hours_time_check`에 막히는 것이 맞으므로, 시험에서는 자정을 넘는 영업에 `closes_next_day`가 필요하다는 경우로 옮겼다.
