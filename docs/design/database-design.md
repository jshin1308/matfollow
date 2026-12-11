# 데이터베이스 설계서

| 항목 | 내용 |
| --- | --- |
| 문서 | 데이터베이스 설계서(Database Design Specification) |
| 따르는 기준 | 데이터 사전 항목(표, 열, 데이터 타입, 관계, 제약 조건, 인덱스). 형식 표준이 따로 없어 PostgreSQL 시스템 카탈로그의 객체 구분을 그대로 쓴다 |
| 대상 | Phase 1 앱 표 35개(`app` 스키마)와 로그인 공식 표 4개(`auth` 스키마) |
| 원본 | `api/src/main/resources/db/migration/`의 Flyway SQL([0003](../decisions/0003-database-and-data-access.md), [0010](../decisions/0010-phase1-schema-migration.md)) |
| 기준 커밋 | `main`의 마이그레이션(`api/src/main/resources/db/migration/`) |
| 작성일 | 2026-12-10 |

이 문서는 DB 구조를 사람이 읽기 쉽게 풀어 쓴 설명서다. 스키마의 유일한 원본은 Flyway SQL이고, 이 문서와 SQL이 다르면 SQL이 맞다. 부록 A의 표 정의는 마이그레이션 11개를 PostgreSQL 18 + PostGIS 3.6(`postgis/postgis:18-3.6`)에 실제로 적용한 뒤 시스템 카탈로그(`pg_attribute`, `pg_constraint`, `pg_index`, `pg_trigger`)에서 뽑았다. 손으로 옮겨 적지 않았으므로 열 이름·타입·제약 정의는 SQL과 글자 단위로 같다.

ERD v19(dbml)와 그 DDL은 검토용 초안이었고 개발 1단계에서 역할을 마쳤다. 회원 기능 표처럼 Phase 2에 만들 표의 초안은 11장에 목록만 남긴다.

## 1. 한눈에 보기

| 항목 | 값 |
| --- | --- |
| DBMS | PostgreSQL 18(오픈 전에는 서버 안의 `postgis/postgis:18-3.6` 컨테이너, 키운 뒤 RDS, [0005](../decisions/0005-hosting-on-aws.md)) |
| 확장 | PostGIS 3.6(좌표), pg_trgm(이름 검색). 둘 다 `public` 스키마([0008](../decisions/0008-database-roles-and-local-db.md)) |
| 스키마 | `app`(앱 표 38개, 함수 9개, Flyway 기록 표), `auth`(Spring Session JDBC·Spring Security WebAuthn 공식 표 4개). 확장(`postgis`, `pg_trgm`)은 `app`에 있다. 기반 마이그레이션 주석은 `public`이라고 했지만 Flyway의 검색 경로가 `app`이라 그곳에 만들어졌다([0018](../decisions/0018-backup-scope-includes-passkeys.md)) |
| 객체 수(`app`) | 표 38개, 외래 키 96개, CHECK 152개(NOT NULL 제외), 트리거 37개(`updated_at` 34개, 쌓기 전용 2개, 상태 동기화 1개) |
| 역할 | 마이그레이션 역할(표 소유, Flyway 실행), 실행 역할(API 접속, `GRANT`받은 권한만) |
| 시간 | 모든 시각은 `timestamptz`(UTC 저장). 날짜만 필요한 값은 `date`(가게 현지 기준) |
| 문자 | 모든 글자 칸은 `text` + 길이 CHECK. 이름 칸은 유니코드 NFC만 받음(`is nfc normalized`) |

## 2. 설계 규약

규약은 설계 문서 "데이터 모델 규약"과 결정 기록 [0010](../decisions/0010-phase1-schema-migration.md)에서 정했다. 아래는 표를 읽을 때 필요한 것만 추린 것이다. 규약은 사람이 지키는 대신 DB 제약과 `SchemaTests`가 CI에서 확인한다.

| 항목 | 규칙 | 확인하는 시험 |
| --- | --- | --- |
| 기본 키 | 내부 번호는 `bigint generated always as identity`. 회원(`users.id`)만 `uuid`(`gen_random_uuid()`). 공개 주소에는 `public_id`(소문자·숫자 10자)를 쓰고 내부 번호는 밖으로 내보내지 않는다 | `SchemaTests` |
| 자연 키 | 코드 표(`platforms.code`, `roles.code`, `common_codes`)와 인허가(`license_places.mgmt_no`)는 자연 키를 기본 키로 쓴다 | — |
| 글자 칸 | `text` + `char_length` CHECK. `varchar(n)`·`char(n)`은 쓰지 않는다(PostgreSQL wiki "Don't Do This") | `SchemaTests` |
| 상태 값 | `text` + CHECK 목록. 운영자가 늘리는 선택지만 공통 코드(8장) | — |
| 공통 열 | 모든 표에 `created_at`. 고칠 수 있는 표에 `updated_at` + `app.set_updated_at` 트리거. 운영자가 관리 화면에서 고치는 21개 표에 `created_by`·`updated_by`(`users.id`) | `SchemaTests` |
| 생애 표현 | 삭제 표시 `deleted_at`, 상태 변화 `status` + 이력 표, 기간 조치 `starts_at`·`ends_at` 세 가지만 쓴다 | — |
| 외래 키 | 모두 물리 FK. 기본은 restrict(`NO ACTION`)이고 주인에 딸린 행만 `ON DELETE CASCADE` | — |
| 고유성 | 삭제 표시가 있는 표는 `WHERE deleted_at IS NULL` 부분 고유 인덱스 | `SmokeBehaviorTests` |
| 파생 값 | 요약 값(`places.status` 등)은 원본과 같은 트랜잭션에서 트리거가 맞춘다 | `SmokeBehaviorTests` |
| 검색 | 이름마다 `search_key`(공백·기호를 뺀 소문자)와 `initials_key`(한글 초성) 생성 열 + GIN(pg_trgm) 인덱스 | `SearchKeyTests` |
| 좌표 | `geography(Point, 4326)`(WGS84 경위도) + GiST 인덱스 | `SchemaTests` |
| 이름 규칙 | 표는 복수형 snake_case. 제약은 `표_열_pkey·key·check·fkey`, 인덱스는 `표_열_idx`. 고유 인덱스는 `_key` | `SchemaTests` |
| 마이그레이션 | `V<yyyyMMddHHmm>__<설명>.sql`. 앞으로만 가고 적용한 파일은 고치지 않는다. 열 삭제·이름 변경은 "추가 → 코드 전환 → 삭제" 두 번의 배포로 나눈다 | Flyway 검증 |

## 3. ERD

도메인별로 나눠 그린다. 표가 많아 관계선이 겹치지 않도록, 모든 관리 표에 붙는 `created_by`·`updated_by` → `users` 관계(43개)는 그림에서 뺐다. 열은 키와 관계를 이해하는 데 필요한 것만 적었고 전체 열은 부록 A에 있다. 그림은 GitHub가 그리는 Mermaid `erDiagram`이다.

### 3.1 전체 구성

```mermaid
flowchart LR
  subgraph codes["코드·설정 (6)"]
    common_codes --- common_code_labels
    site_settings
    site_documents
    message_templates
    blocked_terms
  end
  subgraph auth_admin["회원·관리자 (6)"]
    users --- user_identities
    users --- admins
    roles --- admins
    roles --- role_permissions
    users --- admin_audit_logs
  end
  subgraph place["가게 (7)"]
    license_places --- places
    places --- place_names
    places --- place_hours
    places --- place_links
    places --- place_license_candidates
    places --- place_status_events
  end
  subgraph content["콘텐츠·근거 (9)"]
    platforms --- channels
    people --- channels
    channels --- programs
    programs --- program_hosts
    channels --- media_items
    media_items --- media_people
    media_items --- visits
    visits --- visit_menus
  end
  subgraph operation["운영 (7)"]
    intake_queue
    inquiries
    owner_verifications
    place_restrictions
    mail_outbox
    sync_runs
    event_logs
  end
  places --- visits
  places --- inquiries
  places --- place_restrictions
  places --- owner_verifications
  inquiries --- place_status_events
  sync_runs --- place_status_events
  message_templates --- mail_outbox
  media_items --- intake_queue
```

### 3.2 회원·관리자·권한

```mermaid
erDiagram
  users ||--o{ user_identities : "소셜 계정"
  users ||--o{ admins : "관리자 지정 이력"
  roles ||--o{ admins : "역할"
  roles ||--o{ role_permissions : "권한"
  users ||--o{ admin_audit_logs : "운영자 행동"
  roles ||--o{ admin_invitations : "초대 역할"
  users ||--o{ admin_invitations : "초대한 사람·받은 사람"
  users {
    uuid id PK
    text public_id UK
    text nickname
    text status "active | withdrawn"
  }
  user_identities {
    bigint id PK
    uuid user_id FK
    text provider "kakao | naver | google | apple"
    text subject "공급자 사용자 번호"
    timestamptz deleted_at
  }
  roles {
    text code PK
    text name
    boolean is_system
  }
  role_permissions {
    text role_code PK, FK
    text permission PK "자원.동작"
  }
  admins {
    bigint id PK
    uuid user_id FK
    text role_code FK
    uuid granted_by FK
    timestamptz starts_at
    timestamptz ends_at "NULL = 활성"
  }
  admin_audit_logs {
    bigint id PK
    uuid admin_id FK
    text action
    text target_table
    text target_id
    inet client_ip
    jsonb detail "before, after"
  }
  admin_invitations {
    bigint id PK
    bytea token_hash UK "SHA-256"
    text role_code FK
    text nickname
    uuid created_by FK
    timestamptz expires_at
    uuid accepted_user_id FK
    timestamptz revoked_at
  }
```

### 3.3 가게·인허가

```mermaid
erDiagram
  license_places |o--o| places : "인허가 연결(부분 고유)"
  license_places ||--o{ place_license_candidates : "연결 후보"
  places ||--o{ place_license_candidates : "직접 등록 가게"
  places ||--o{ place_names : "별칭·번역"
  places ||--o{ place_hours : "영업시간"
  places ||--o{ place_links : "외부 링크"
  places ||--o{ place_status_events : "영업 상태 이력"
  license_places {
    text mgmt_no PK
    text service_code
    text name
    boolean is_open
    geography geom
    timestamptz source_updated_at
  }
  places {
    bigint id PK
    text public_id UK
    text source "license | manual"
    text license_mgmt_no FK
    text name
    text country_code
    geography geom
    text status "트리거가 맞춤"
    timestamptz deleted_at
  }
  place_names {
    bigint id PK
    bigint place_id FK
    text name
    text kind "alias | translation"
  }
  place_hours {
    bigint id PK
    bigint place_id FK
    smallint weekday "1=월 ~ 7=일"
    time opens_at
    time closes_at
    boolean closes_next_day
  }
  place_links {
    bigint id PK
    bigint place_id FK
    text kind
    text service
    text url
  }
  place_license_candidates {
    bigint id PK
    bigint place_id FK
    text mgmt_no FK
    text status "pending | linked | rejected"
  }
  place_status_events {
    bigint id PK
    bigint place_id FK
    text status
    text source
    date observed_on
    bigint inquiry_id FK
    bigint sync_run_id FK
  }
```

### 3.4 콘텐츠·근거

```mermaid
erDiagram
  platforms ||--o{ channels : ""
  platforms ||--o{ media_items : ""
  people |o--o{ channels : "대표 출연자"
  channels ||--o{ programs : ""
  programs ||--o{ program_hosts : "고정 출연자"
  people ||--o{ program_hosts : ""
  channels ||--o{ media_items : ""
  programs |o--o{ media_items : ""
  media_items ||--o{ media_people : "콘텐츠별 출연자"
  people ||--o{ media_people : ""
  media_items ||--o{ visits : "근거"
  places ||--o{ visits : "근거"
  visits ||--o{ visit_menus : "메뉴"
  platforms {
    text code PK "youtube"
    text category
    text status
  }
  people {
    bigint id PK
    text public_id UK
    text name
  }
  channels {
    bigint id PK
    text platform_code FK
    text external_id
    text name
    bigint owner_person_id FK
  }
  programs {
    bigint id PK
    bigint channel_id FK
    text name
  }
  media_items {
    bigint id PK
    text public_id UK
    text platform_code FK
    bigint channel_id FK
    bigint program_id FK
    text external_id "영상 번호"
    date published_on
    boolean is_sponsored
    text status "draft | done | skipped"
  }
  visits {
    bigint id PK
    bigint place_id FK
    bigint media_item_id FK
    int scene_sec
    text summary
    text status "draft | published | skipped | unlinked"
    timestamptz published_at
  }
  visit_menus {
    bigint id PK
    bigint visit_id FK
    text name
  }
```

### 3.5 운영

```mermaid
erDiagram
  inquiries ||--o{ intake_queue : "영상 제보"
  media_items |o--o{ intake_queue : "입력 시작"
  platforms |o--o{ intake_queue : ""
  places |o--o{ inquiries : "가게 문의"
  inquiries ||--o{ owner_verifications : "관계자 확인"
  places ||--o{ owner_verifications : ""
  places ||--o{ place_restrictions : "노출 조치"
  inquiries |o--o{ place_restrictions : "요청 문의"
  inquiries |o--o{ place_status_events : "제보 근거"
  sync_runs |o--o{ place_status_events : "동기화 근거"
  message_templates |o--o{ mail_outbox : "보낼 때 쓴 판"
  intake_queue {
    bigint id PK
    text url
    text status "waiting | in_progress | published | skipped"
    uuid claimed_by FK
    timestamptz claimed_at
    bigint media_item_id FK
  }
  inquiries {
    bigint id PK
    bigint place_id FK
    text requester_type
    text type_code
    text reply_email
    text privacy_kind
    text status "new | in_progress | done | rejected"
    date due_on
  }
  owner_verifications {
    bigint id PK
    bigint place_id FK
    bigint inquiry_id FK
    text method
  }
  place_restrictions {
    bigint id PK
    bigint place_id FK
    text kind "ranking_excluded | reviews_closed | hidden"
    text reason_code
    timestamptz starts_at
    timestamptz ends_at
  }
  mail_outbox {
    bigint id PK
    text template
    text to_email
    text status "queued | sent | failed"
    timestamptz next_attempt_at
  }
  sync_runs {
    bigint id PK
    text job
    text status "running | ok | failed"
  }
  event_logs {
    bigint id PK
    timestamptz occurred_at PK
    text event_type
    uuid anon_id
    text entry
  }
```

## 4. 표 목록

"성격"은 데이터가 어떻게 바뀌는지를 뜻한다. 기준은 기준 정보(운영자가 관리), 업무(사용자·운영자 행동으로 생기고 상태가 바뀜), 이력(쌓기만 함), 사본(외부 원본을 복사), 큐(처리되면 지움)다. "실행 역할"은 API가 접속하는 역할이 받은 권한이다(S=SELECT, I=INSERT, U=UPDATE, D=DELETE).

| # | 표 | 모듈 | 성격 | 설명 | 열 | CHECK | FK | 실행 역할 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | `common_codes` | operation | 기준 | 공통 코드(그룹 × 코드, 상위 코드) | 9 | 3 | 2 | SIUD |
| 2 | `common_code_labels` | operation | 기준 | 공통 코드의 언어별 이름 | 8 | 4 | 3 | SIUD |
| 3 | `site_settings` | operation | 기준 | 운영 설정(키 → JSON 값). 점검 모드 등 | 6 | 1 | 2 | SIUD |
| 4 | `site_documents` | operation | 기준 | 약관·처리방침·운영 기준·공지(판 단위, 게시 뒤 고치지 않음) | 11 | 3 | 2 | SIUD |
| 5 | `message_templates` | operation | 기준 | 메일 템플릿(종류 × 채널 × 언어 × 판) | 12 | 6 | 2 | SIUD |
| 6 | `blocked_terms` | operation | 기준 | 금지어(화면 문구 금지 표현, 스팸 단어) | 9 | 3 | 2 | SIUD |
| 7 | `users` | operation | 업무 | 회원 번호. Phase 1은 운영자 계정만 | 8 | 5 | 0 | SIUD |
| 8 | `user_identities` | operation | 업무 | 회원 1 : 소셜 계정 N | 8 | 2 | 1 | SIUD |
| 9 | `roles` | operation | 기준 | RBAC 역할(`owner`, `operator` 기본) | 9 | 3 | 2 | SIUD |
| 10 | `role_permissions` | operation | 기준 | 역할 ↔ 권한(`자원.동작`) | 6 | 1 | 3 | SIUD |
| 11 | `admins` | operation | 이력 | 관리자 지정 이력(해제는 `ends_at`) | 8 | 1 | 3 | SIUD |
| 12 | `admin_audit_logs` | operation | 이력 | 관리자 접속기록. 쌓기만 함(트리거) | 11 | 5 | 1 | SI |
| 13 | `license_places` | place | 사본 | 행정안전부 인허가 원본 사본(폐업 포함) | 16 | 7 | 0 | SIUD |
| 14 | `places` | place | 업무 | 우리 가게(근거가 붙는 단위) | 28 | 16 | 3 | SIUD |
| 15 | `place_names` | place | 기준 | 가게 별칭·번역 이름 | 11 | 3 | 3 | SIUD |
| 16 | `place_hours` | place | 기준 | 요일별 영업시간 | 12 | 3 | 3 | SIUD |
| 17 | `place_links` | place | 기준 | 지도·예약·배달·공식·SNS 링크 | 10 | 4 | 3 | SIUD |
| 18 | `place_license_candidates` | place | 업무 | 직접 등록 가게 ↔ 새 인허가 연결 후보 | 9 | 3 | 3 | SIUD |
| 19 | `place_status_events` | place | 이력 | 영업 상태 이력. 쌓기만 함(트리거) | 10 | 3 | 4 | SI |
| 20 | `platforms` | content | 기준 | 콘텐츠 플랫폼(Phase 1은 `youtube`) | 12 | 5 | 2 | SIUD |
| 21 | `people` | content | 기준 | 출연자 | 9 | 3 | 2 | SIUD |
| 22 | `channels` | content | 기준 | 채널·계정 | 11 | 4 | 4 | SIUD |
| 23 | `programs` | content | 기준 | 코너·시리즈 | 8 | 1 | 3 | SIUD |
| 24 | `program_hosts` | content | 기준 | 프로그램 고정 출연자 | 6 | 0 | 4 | SIUD |
| 25 | `media_items` | content | 업무 | 근거의 출처 콘텐츠(영상) | 21 | 10 | 5 | SIUD |
| 26 | `media_people` | content | 업무 | 콘텐츠별 출연자 | 7 | 1 | 4 | SIUD |
| 27 | `visits` | content | 업무 | 근거(콘텐츠에 나온 가게). 공개 단위 | 15 | 7 | 5 | SIUD |
| 28 | `visit_menus` | content | 업무 | 근거별 메뉴 | 9 | 2 | 3 | SIUD |
| 29 | `intake_queue` | operation | 큐 | 근거 입력 대기열 | 13 | 6 | 5 | SIUD |
| 30 | `inquiries` | operation | 업무 | 제보·문의·개인정보 요청 | 17 | 9 | 3 | SIUD |
| 31 | `owner_verifications` | operation | 이력 | 가게 관계자 확인 결과(서류는 저장 안 함) | 8 | 1 | 3 | SIUD |
| 32 | `place_restrictions` | operation | 업무 | 노출 조치(순위 제외·리뷰 닫기·숨김) | 11 | 5 | 4 | SIUD |
| 33 | `mail_outbox` | operation | 큐 | 메일 발송함(트랜잭션 아웃박스) | 13 | 5 | 1 | SIUD |
| 34 | `sync_runs` | operation | 이력 | 정기 작업 실행 기록 | 11 | 3 | 0 | SIUD |
| 35 | `event_logs` | operation | 이력 | 행동 로그(익명 ID, 위치 없음) | 11 | 3 | 0 | SIUD |
| 36 | `admin_invitations` | operation | 업무 | 운영자 초대(1회용, 7일 만료, 토큰은 해시만). [0022](../decisions/0022-operator-invitation-links.md) | 12 | 6 | 4 | SIU |
| 37 | `import_runs` | content | 이력 | 일괄 등록 한 번의 진행 상태. [0030](../decisions/0030-bulk-import-csv.md) | 10 | 3 | 1 | SIU |
| 38 | `import_run_rows` | content | 이력 | 일괄 등록의 행별 결과(쌓기만 함) | 7 | 2 | 0 | SI |

"모듈"은 이 표를 주로 다루는 API 패키지([0002](../decisions/0002-monorepo-and-stack.md)의 `place`·`content`·`operation`)다. 설계 문서는 회원 표를 Phase 2의 `member` 모듈에 두지만, Phase 1의 `users`는 운영자 계정용이라 `operation`이 다룬다. 다른 모듈의 표를 바로 읽지 않고 그 모듈의 공개 API를 거친다(Spring Modulith 시험).

`auth` 스키마의 공식 표 4개(`spring_session`, `spring_session_attributes`, `user_entities`, `user_credentials`)는 Spring 라이브러리가 직접 읽고 쓴다. 앱 코드는 이 표에 쓰지 않는다. 예외는 내 패스키 목록·해제(`PasskeyMapper`)로, 이름·시각만 읽고 해제할 때 그 운영자의 행을 잠근 뒤 지운다. 공개키 같은 검증 값은 읽지 않는다([0020](../decisions/0020-passkey-second-factor.md), 부록 B). 라이브러리가 표 이름에 스키마를 붙이지 않아 API 연결의 검색 경로에 `auth`를 더한다.

## 5. 핵심 무결성 규칙

DB가 직접 지키는 업무 규칙이다. 어기면 SQL 오류가 나고, API는 이를 409·422로 바꿔 돌려준다([API 명세서](api-specification.md) 6장). 서버 코드는 같은 규칙을 먼저 검사해 사용자에게 알맞은 오류 코드를 주고, DB 제약은 마지막 방어선이다.

### 5.1 트리거

| 트리거 | 표 | 동작 |
| --- | --- | --- |
| `*_set_updated_at` (32개) | 고칠 수 있는 모든 앱 표 | `BEFORE UPDATE`에서 `updated_at := now()`. 앱은 `updated_at`을 직접 채우지 않는다 |
| `admin_audit_logs_append_only` | `admin_audit_logs` | `BEFORE UPDATE OR DELETE`에서 `admin_audit_logs_guard()`를 부른다. UPDATE는 늘 `restrict_violation`(SQLSTATE 23001) 오류이고, DELETE는 `occurred_at`이 3년 지난 행만 허용한다(보관 기간이 지나면 파기, 개인정보 보호법 제21조). 실행 역할에는 처음부터 UPDATE·DELETE 권한도 없다(이중 방어). 실제 파기는 정리 Job이 한다(M6) |
| `place_status_events_append_only` | `place_status_events` | `BEFORE UPDATE OR DELETE`에서 `reject_change()`가 `restrict_violation` 오류. 실행 역할에는 UPDATE·DELETE 권한이 없다 |
| `place_status_events_sync` | `place_status_events` | `AFTER INSERT`에서 그 가게의 가장 최근 이력(`observed_on desc, id desc`)으로 `places.status`·`status_source`·`closed_on`을 같은 트랜잭션에서 맞춘다. 그래서 `places.status`는 직접 고치지 않는다 |

`place_status_events_sync`는 "가장 최근"을 넣은 순서가 아니라 확인한 날(`observed_on`)로 판단한다. 그래서 운영자가 과거 날짜의 폐업 확인을 늦게 넣어도, 그보다 뒤에 확인한 "영업 중" 이력이 있으면 상태는 "영업 중"으로 남는다.

### 5.2 업무 규칙 CHECK

| 제약 | 규칙 | 업무상 뜻 |
| --- | --- | --- |
| `users_withdrawn_check` | `status = 'withdrawn'` ⇔ `withdrawn_at`이 있음 | 탈퇴 상태와 탈퇴 시각이 어긋나지 않음 |
| `admins_period_check` | `ends_at`이 있으면 `starts_at`보다 뒤 | 관리자 지정 기간이 거꾸로 되지 않음 |
| `admin_audit_logs_export_reason_check` | `action = 'export'`면 `reason` 필수 | 개인정보 내보내기는 사유가 있어야 함(안전성 확보조치 기준의 다운로드 점검) |
| `role_permissions_permission_check` | `^[a-z_]+[.][a-z_]+$` | 권한 이름은 `자원.동작` 형식 |
| `place_hours_time_check` | 휴무일이면 두 시각이 모두 없고, 아니면 둘 다 있으며 닫는 시각이 여는 시각보다 늦음(자정을 넘기면 `closes_next_day`) | 영업시간이 말이 되는 값만 들어옴 |
| `visits_published_check` | `published`일 때만 `published_at`이 있음(단 `skipped`·`unlinked`는 예외) | 공개 시각 없는 공개, 공개되지 않았는데 공개 시각이 있는 초안을 막음 |
| `visits_skip_reason_required_check` | `skipped`·`unlinked`면 `skip_reason` 필수 | 제외·해제에는 사유가 있어야 함 |
| `intake_queue_claim_check` | `claimed_by`와 `claimed_at`은 함께 있거나 함께 없음 | "입력 중" 표시가 반쪽만 남지 않음 |
| `inquiries_reply_email_consent_check` | `reply_email`이 있으면 `consented_at` 필수 | 회신 이메일은 수집·이용 동의를 받은 때만 저장(개인정보 보호법 제15조) |
| `inquiries_closed_at_check` | `status`가 `done`·`rejected` ⇔ `closed_at`이 있음 | 파기 기준 시각(처리 완료일부터 5일, POL-PRIV-04)이 상태와 어긋나지 않음. 다시 열면 `closed_at`을 비운다 |
| `inquiries_privacy_due_check` | 개인정보 요청(`privacy_kind`)이면 `due_on` 필수 | 10일 처리 기한이 빠지지 않음(개인정보보호법 제35조~제37조) |
| `place_restrictions_period_check` | `ends_at`이 있으면 `starts_at`보다 뒤 | 기간이 거꾸로 되지 않음 |
| `place_restrictions_hidden_period_check` | 기간 숨김은 최대 90일 | 기간 숨김 단계(설계 문서 노출 조치 3단계) |
| `place_restrictions_hidden_reason_check` | 기간 없는 숨김은 `privacy`·`safety`·`legal`·`evidence_gone` 사유만 | 무기한 숨김은 예외 사유가 있을 때만(4단계) |
| `*_name_check`(이름 칸) | 길이 + `is nfc normalized` | 자모가 풀린(NFD) 이름이 들어와 검색·고유성이 깨지는 것을 막음. 서버는 저장 전에 NFC로 바꾼다 |
| `*_public_id_check` | `^[a-z0-9]{10}$` | 주소용 번호 형식 |

### 5.3 고유성

| 인덱스 | 대상 | 뜻 |
| --- | --- | --- |
| `user_identities_provider_subject_key` | `(provider, subject) WHERE deleted_at IS NULL` | 같은 소셜 계정은 회원 한 명에게만 연결 |
| `admins_user_id_active_key` | `(user_id) WHERE ends_at IS NULL` | 활성 관리자 지정은 한 사람에 하나 |
| `places_license_mgmt_no_key` | `(license_mgmt_no) WHERE deleted_at IS NULL` | 인허가 한 건은 우리 가게 하나에만 연결(일대일) |
| `visits_place_id_media_item_id_key` | `(place_id, media_item_id) WHERE deleted_at IS NULL` | 같은 영상의 같은 가게 근거는 하나. 해제(`unlinked`)도 행이 남으므로, 다시 연결할 때는 새 행을 만들지 않고 그 행의 상태를 바꾼다 |
| `media_items_platform_code_external_id_key` | `(platform_code, external_id)` | 같은 영상은 한 번만 등록 |
| `channels_platform_code_external_id_key` | `(platform_code, external_id)` | 같은 채널은 한 번만 등록 |
| `blocked_terms_kind_term_key` | `(kind, term) WHERE deleted_at IS NULL` | 같은 금지어 중복 방지 |
| `place_links_place_id_service_key` | `(place_id, service)` | 가게마다 서비스별 링크 하나 |
| `place_names_place_id_kind_name_key` | `(place_id, kind, name)` | 같은 별칭 중복 방지 |
| `site_documents_kind_lang_version_key`, `message_templates_code_channel_lang_version_key` | 판 번호 | 같은 판 번호 중복 방지 |

### 5.4 삭제 정책

| 대상 | 방법 | 이유 |
| --- | --- | --- |
| 가게·출연자·채널·프로그램·콘텐츠·근거·금지어·역할 | `deleted_at` 삭제 표시. 휴지통에서 되살림 | 근거와 주소가 다른 곳에서 참조되고, 실수를 되돌려야 함 |
| 회원 | 지우지 않고 익명화(`status = 'withdrawn'`, `user_identities.subject` 지움) | 처리자 열(`created_by` 등)이 회원 번호를 가리킴 |
| 주인에 딸린 행(`place_names`·`place_hours`·`place_links`·`place_license_candidates`·`program_hosts`·`media_people`·`visit_menus`·`common_code_labels`·`role_permissions`) | `ON DELETE CASCADE`. 주인 행을 실제로 지울 때만 함께 지워짐 | 주인 없이 의미가 없음 |
| 이력(`admin_audit_logs`, `place_status_events`) | 고치지 않음(트리거). `admin_audit_logs`는 3년이 지난 행만 지울 수 있고, `place_status_events`는 지우지 않음 | 법정 접속기록(3년 보관 뒤 파기), 폐업 판정 근거 |
| 큐·개인정보 칸 | 보관 기한이 지나면 지움(9장) | 개인정보 최소 보관 |

## 6. 상태 값 사전

CHECK 목록으로 정한 값이다. 값을 더하거나 빼려면 마이그레이션이 필요하다. 화면 문구는 이 값을 키로 화면이 고른다.

| 표.열 | 값 | 뜻 |
| --- | --- | --- |
| `users.status` | `active`, `withdrawn` | 활성, 탈퇴(익명화) |
| `user_identities.provider` | `kakao`, `naver`, `google`, `apple` | 소셜 로그인 공급자. Phase 1 운영자는 `kakao`·`google`만 씀 |
| `site_documents.kind` | `terms`, `privacy`, `review_policy`, `notice` | 이용약관, 개인정보 처리방침, 리뷰·순위 운영 기준(Phase 2), 공지 |
| `message_templates.channel` | `mail` | 메일. 알림함·푸시는 Phase 2 |
| `blocked_terms.kind` | `forbidden_phrase`, `spam` | 화면 문구 금지 표현("○○ 추천" 등), 제보·문의 스팸 단어 |
| `license_places.service_code` | `general_restaurant`, `rest_restaurant`, `bakery` | 일반음식점, 휴게음식점, 제과점영업 |
| `places.source` | `license`, `manual` | 인허가에서 등록, 직접 등록 |
| `places.coord_source` | `license`, `juso`, `nominatim`, `manual` | 인허가 좌표, 도로명주소 DB(Phase 2), OpenStreetMap 지오코더(해외, Phase 2), 운영자가 지도에서 찍음 |
| `places.status`, `place_status_events.status` | `open`, `closed`, `unknown` | 영업 중, 폐업, 확인 필요 |
| `places.status_source`, `place_status_events.source` | `license`, `submission`, `admin` | 인허가 동기화, 제보 확인, 운영자 확인 |
| `place_names.kind` | `alias`, `translation` | 간판·줄임말, 번역 이름 |
| `place_links.kind` | `map`, `booking`, `delivery`, `official`, `sns` | 지도, 예약, 배달, 공식 홈페이지, SNS |
| `place_links.service` | `kakao_map`, `naver_map`, `google_maps`, `naver_booking`, `catchtable`, `baemin`, `coupangeats`, `website`, `instagram` | 서비스. 서비스별로 허용 도메인을 서버가 검사 |
| `place_license_candidates.status` | `pending`, `linked`, `rejected` | 확인 대기, 연결함, 다른 가게로 판정 |
| `platforms.category` | `video`, `social`, `streaming`, `blog`, `broadcast`, `ott`, `podcast`, `web` | 플랫폼 종류 |
| `platforms.status` | `active`, `ended` | 서비스 중, 종료(기록은 남김) |
| `media_items.link_status` | `ok`, `private`, `removed`, `platform_ended` | 정상, 비공개 전환, 삭제됨, 플랫폼 종료 |
| `media_items.status` | `draft`, `done`, `skipped` | 입력 중, 입력 끝, 영상 전체 제외 |
| `media_people.role` | `host`, `guest` | 진행자, 게스트 |
| `visits.status` | `draft`, `published`, `skipped`, `unlinked` | 초안, 공개, 이 가게만 제외, 연결 오류로 해제 |
| `intake_queue.status` | `waiting`, `in_progress`, `published`, `skipped` | 대기, 입력 중, 공개 끝, 제외 |
| `intake_queue.source` | `admin`, `member` | 운영자가 넣음, 회원 제보(Phase 2) |
| `inquiries.requester_type` | `visitor`, `member`, `owner` | 비로그인 방문자, 회원(Phase 2), 가게 관계자 |
| `inquiries.privacy_kind` | `access`, `correction`, `deletion`, `suspension` | 열람, 정정, 삭제, 처리정지 |
| `inquiries.status` | `new`, `in_progress`, `done`, `rejected` | 접수, 처리 중, 처리 끝, 반려 |
| `people.visibility` | `public`, `noindex`, `hidden` | 공개, 검색엔진에서 뺌(페이지는 둠), 페이지를 내림(POL-NAME-07 권리자 요청) |
| `place_restrictions.kind` | `ranking_excluded`, `reviews_closed`, `hidden` | 순위 제외(1단계), 리뷰·별점 닫기(2단계, Phase 2), 숨김(3·4단계: 기간 있음·없음) |
| `mail_outbox.status` | `queued`, `sent`, `failed` | 보낼 차례, 보냄, 재시도 한도를 넘겨 실패 |
| `sync_runs.job` | `license`, `juso`, `map_tiles`, `backup`, `link_check` | 인허가 동기화, 도로명주소(Phase 2), 지도 파일(Phase 2), 매일 백업, 근거 링크 점검 |
| `sync_runs.status` | `running`, `ok`, `failed` | 실행 중, 성공, 실패 |
| `import_runs.status` | `running`, `done`, `failed` | 처리 중(10분 넘게 진척이 없으면 실패로 보임), 끝남, 멈춤 |
| `import_run_rows.status` | `created`, `skipped`, `failed` | 근거 초안 만듦, 이미 연결돼 건너뜀, 오류 |
| `event_logs.entry` | `search`, `video_link`, `map`, `share`, `direct` | 들어온 길 |

## 7. 상태 전이

### 7.1 근거(`visits.status`)

근거는 공개·제외·해제를 가게마다 정하는 단위다. 영상 하나에 가게가 셋이면 둘만 공개하고 하나는 제외할 수 있다.

```mermaid
stateDiagram-v2
  [*] --> draft: 가게 연결
  draft --> published: 공개(체크리스트 통과, published_at 기록)
  draft --> skipped: 이 가게만 제외(skip_reason)
  published --> unlinked: 연결 오류로 해제(skip_reason)
  skipped --> draft: 다시 입력
  unlinked --> published: 다시 연결(같은 행, published_at 유지)
  skipped --> published: 공개
```

`published_at`은 처음 공개한 시각이고 새 영상 48시간 기준을 재는 데 쓴다. `visits_published_check` 때문에 `draft`로 되돌릴 때는 `published_at`을 비워야 한다. 그래서 해제한 근거를 고쳐 다시 공개할 때는 `draft`를 거치지 않고 `unlinked → published`로 바로 바꾼다. 제약은 그대로 둔다([0015](../decisions/0015-pre-launch-schema-gap-fixes.md)).

### 7.2 입력 대기열(`intake_queue.status`)

```mermaid
stateDiagram-v2
  [*] --> waiting: 링크 넣기
  waiting --> in_progress: 입력 시작(claimed_by, claimed_at)
  in_progress --> waiting: 놓기 또는 30분 저장 없음
  in_progress --> published: 근거 하나 이상 공개
  in_progress --> skipped: 영상 전체 제외
  waiting --> skipped: 제외
```

### 7.3 문의(`inquiries.status`)

`new → in_progress → done | rejected`. 개인정보 요청은 본인 확인(`verified_at`) 전에는 `done`으로 넘기지 않는다(서버 규칙). `done`·`rejected`로 넘길 때 `closed_at`을 채우고, 다시 열 때 비운다(`inquiries_closed_at_check`). 정리 작업은 `closed_at`부터 5일 안에 개인 식별 칸을 비운다. 회신 이메일을 받으면 동의 시각(`consented_at`)을 함께 저장한다.

### 7.4 메일(`mail_outbox.status`)

`queued → sent`. 보내기에 실패하면 `attempts`를 늘리고 `next_attempt_at`을 뒤로 미룬 채 `queued`에 남는다. `attempts`가 한도(10)에 닿으면 `failed`가 되어 관리자 화면의 다시 보내기 대상이 된다.

## 8. 공통 코드

운영자가 늘리는 선택지는 `common_codes`(그룹 × 코드)와 `common_code_labels`(언어별 이름)에 둔다. 열 설명이 가리키는 그룹은 아래 여섯이다. 앞의 세 그룹은 서비스 정책서(`docs/planning/service-policy.md`)의 POL-INQ-02·POL-RESTRICT-03·POL-CONT-02가 정한 코드와 한국어 이름을 `V202612101510__seed_codes_and_setting_shapes.sql`이 넣었다(코드 값의 원본은 정책서, [0016](../decisions/0016-common-code-seeds-and-setting-shapes.md)). 코드 값은 만든 뒤 바꾸지 않고, 쓰지 않게 되면 `is_active`만 끈다. 뒤의 세 그룹은 공식 목록을 확인할 수 없거나 정할 때가 아니어서 넣지 않았다.

| 그룹 | 쓰는 열 | 처음 값 |
| --- | --- | --- |
| `inquiry_type` | `inquiries.type_code` | `info_error`(정보 오류), `link_error`(근거 연결 오류), `exclusion_request`(노출 제외 요청), `rights_holder`(권리자 요청), `ad_inquiry`(광고 문의), `video_submission`(영상 제보), `service_feedback`(서비스 제보), `privacy_request`(개인정보 요청). 넣음. Phase 2 유형(`review_removal`, `review_manipulation`, `ranking_dispute`)은 리뷰와 함께 더한다 |
| `restriction_reason` | `place_restrictions.reason_code` | `business_load`, `review_attack`, `closure`, `privacy`, `safety`, `legal`, `evidence_gone`. 넣음 |
| `skip_reason` | `media_items.skip_reason`, `visits.skip_reason` | `unidentifiable`(가게 특정 불가), `overseas`(해외 가게), `conflict`(이해관계), `not_food`(음식점이 아님), `duplicate`(같은 가게·영상 중복), `wrong_link`(연결 오류), `content_gone`(영상 삭제·비공개). 넣음. `not_original`(원 채널 영상이 아님, POL-CONT-11)은 다음 시드 마이그레이션으로 더한다(IDEA-057) |
| `business_type` | `places.business_type` | 넣지 않음. 공식 원본은 행정안전부 인허가 자료의 업태구분명 값 자체이고 값 목록이 따로 공개되지 않는다. 인허가 적재 작업이 처음 만나는 값을 코드로 등록한다(2단계) |
| `food_group` | `places.food_group` | 넣지 않음. 지도 필터의 음식 종류로, 인허가 업태와 별개로 운영자가 고른다. 4단계 화면 설계에서 한국표준산업분류(11차) 음식점업 세세분류를 출발점으로 정한다 |
| `menu_size` | `visit_menus.size_code` | 넣지 않음. 공식 기준이 없어 3단계 입력 도구에서 필요할 때 정한다 |

`inquiry_type`별 처리 기한(`due_on`)은 [상세 설계서](software-design-description.md) F-11에 있다.

### 8.1 운영 설정 키(`site_settings`)

키 하나에 JSON 값 하나를 둔다. 아래 세 키는 `site_settings_value_check`(함수 `site_setting_value_is_valid`)가 값 형식을 검사한다. 정한 키의 값에 필드를 더하는 것은 허용하고, 정하지 않은 키는 검사하지 않는다. 관리자 API도 저장 전에 같은 형식을 검사하고, DB 검사는 마지막 방어선이다(DB에서 직접 고칠 때도 지킨다).

| 키 | 형식 | 기본값 | 공개 | 근거 |
| --- | --- | --- | --- | --- |
| `maintenance` | `{ "enabled": boolean, "message": null 또는 1~200자 }` | `{"enabled": false, "message": null}` | 예(`GET /v1/site-settings`) | 설계서 F-20, [점검 모드 runbook](../runbooks/maintenance-mode.md) |
| `operator_alert_emails` | `{ "recipients": [이메일 주소, 최대 10개] }`. 주소 형식은 WHATWG HTML 표준의 "valid e-mail address", 길이는 RFC 5321의 254자 | `{"recipients": []}` | 아니요 | UX 제안 P9. 운영자 개인 계정이 아닌 업무 주소를 권한다 |
| `holidays` | `{ "연도": [{ "date": "YYYY-MM-DD", "name": 1~50자 }] }`. 날짜는 달력에 있고 그 연도에 속해야 함 | `{}` | 아니요 | POL-OPS-05(「관공서의 공휴일에 관한 규정」). 한국천문연구원이 매년 내는 다음 해 월력요항을 보고 운영자가 넣는다 |

공개 API는 코드의 공개 허용 키(`maintenance`)만 읽고, 값은 공개 형식(record)의 필드로만 옮긴다([0013](../decisions/0013-api-conventions-and-errors.md)).

## 9. 인덱스와 대표 쿼리

| 쓰임 | 쿼리 모양 | 쓰는 인덱스 |
| --- | --- | --- |
| 지도 핀 | `geom && ST_MakeEnvelope(서,남,동,북,4326)::geography` + 공개 조건 | `places_geom_idx`(GiST), `visits_place_id_status_idx` |
| 가까운 순 | `ORDER BY geom <-> 기준점` + `LIMIT` | `places_geom_idx`(GiST KNN) |
| 이름 검색 | `search_key % :q` 또는 `search_key LIKE '%' || :q || '%'`, `similarity()` 정렬 | `places_search_key_trgm_idx`, `place_names_search_key_trgm_idx` |
| 초성 검색 | 입력이 모두 초성이면 `initials_key LIKE '%' || :q || '%'` | `places_initials_key_trgm_idx`, `place_names_initials_key_trgm_idx` |
| 지역 페이지 | `country_code = 'KR' AND admin_area = ? AND locality = ?` | `places_country_code_admin_area_locality_idx` |
| 영상 속 맛집 | `visits WHERE media_item_id = ? AND status = 'published'` | `visits_media_item_id_idx` |
| 영상 중복 확인 | `media_items WHERE platform_code = ? AND external_id = ?` | `media_items_platform_code_external_id_key` |
| 인허가 매칭 | `license_places WHERE search_key % :q` + 거리 | `license_places_search_key_trgm_idx`, `license_places_geom_idx` |
| 대기열 | `intake_queue WHERE status = 'waiting' ORDER BY id` | `intake_queue_status_id_idx` |
| 메일 발송 | `mail_outbox WHERE status = 'queued' AND next_attempt_at <= now()` | `mail_outbox_status_next_attempt_at_idx` |
| 지금 유효한 노출 조치 | `place_restrictions WHERE place_id = ? AND starts_at <= now() AND (ends_at IS NULL OR ends_at > now())` | `place_restrictions_place_id_ends_at_idx`(`now()`는 IMMUTABLE이 아니라 부분 인덱스 조건에 못 씀) |
| 상태 이력 | `place_status_events WHERE place_id = ? ORDER BY observed_on DESC, id DESC LIMIT 1` | `place_status_events_place_id_observed_on_id_idx` |
| 활동 기록 | 운영자·대상·정보주체별 기간 조회 | `admin_audit_logs_*_idx` 3개 |

pg_trgm의 `%`·`LIKE '%…%'`는 세 글자 묶음(trigram)으로 인덱스를 탄다. 한글 두 글자 이하 검색어는 trigram이 충분히 생기지 않아 인덱스 효율이 떨어지므로, 서버는 두 글자 이하일 때 앞부분 일치(`LIKE :q || '%'`)로 바꾸거나 결과 수를 줄인다. 실제 실행 계획은 3단계에서 데이터를 넣은 뒤 `EXPLAIN (ANALYZE, BUFFERS)`로 확인하고 매퍼 시험에 남긴다.

## 10. 보관과 파기

보관 기간 숫자의 원본은 서비스 정책서 17장 "정책 숫자 모음"(POL-PRIV-04 등)이다. 아래는 그 기간을 DB에서 어떻게 지키는지 적은 것이고, 기간이 바뀌면 정책서를 먼저 고친다.

| 데이터 | 보관 | 파기 방법 | 근거 |
| --- | --- | --- | --- |
| `event_logs` 원본 | 14개월 | 매일 정리 작업이 `occurred_at` 기준으로 삭제. 행이 1천만 건을 넘으면 월별 파티션으로 바꿔 파티션째 삭제 | 설계 결정(GA4 최대 보관 기간 기준), 목적 달성 시 파기 |
| `event_monthly_stats`(Phase 2) | 계속 | — | 개인을 알아볼 값 없음 |
| `admin_audit_logs` | 3년 | 정리 작업이 `occurred_at`이 3년 지난 행을 삭제(트리거가 그 행만 허용, M6에서 Job) | POL-AUTH-04·POL-PRIV-10(안전성 확보조치 기준: 권한 기록 3년, 접속기록 2년 이상) |
| `inquiries.reply_email` | 처리 완료일부터 5일(`reply_email_purge_on`) | 정리 작업이 칸을 `NULL`로 | POL-PRIV-04(개인정보 보호법 제21조, 표준 개인정보 보호지침 5일) |
| `inquiries` 본문·이름 등 개인 식별 칸 | 처리 완료일(`closed_at`)부터 5일. 노출 조치·임시조치의 근거가 된 문의는 조치가 끝날 때까지 | 정리 작업이 `closed_at` 기준으로 개인 식별 칸만 비우고 행은 남긴다(정리 작업을 만드는 PR에서) | POL-PRIV-04 |
| `inquiries` 처리 기록(유형, 대상 가게, 접수·처리 일시, 결과) | 계속 | — | 개인을 알아볼 값 없음, SLO 집계 |
| `mail_outbox` | 보낸 뒤 5일(`purge_after`) | 정리 작업이 행 삭제 | POL-PRIV-04 |
| 개인정보 열람 내보내기 파일 | 3일 | S3 수명 주기 규칙 | 설계 결정(워드프레스 기본값) |
| 관계자 확인 서류 사진 | 저장 안 함 | 확인 즉시 지우고 `owner_verifications`에 결과만 | 설계 결정 |
| `auth.spring_session` | 세션 만료까지(30분 유휴·12시간 절대) | Spring Session의 내장 정리 작업이 만료 행을 지운다([0019](../decisions/0019-operator-login-and-session.md)) | 별도 백업에는 구조만 담고 데이터는 뺀다. 운영자 패스키(`user_entities`, `user_credentials`)는 담는다([0018](../decisions/0018-backup-scope-includes-passkeys.md)) |
| `place_status_events`, `admins` | 계속 | — | 폐업 판정 근거, 권한 부여·말소 기록 |
| RDS 자동 백업 / 시점 복구 | 7일 / 7일(자동 백업 보관 기간 안) | RDS | 배포 가이드·운영 매뉴얼가 다룸 |
| `pg_dump` 별도 백업 | 일별 30일, 월별 12개월 | S3 수명 주기 | 3-2-1 백업 원칙 |

## 11. Phase 2로 미룬 표

ERD v19의 49개 표 중 아래 14개는 Phase 1 마이그레이션에 없다(2026-12-10 사용자 결정). Phase 2 마이그레이션을 쓸 때 ERD v19 초안을 출발점으로 삼되, 이 문서 2장의 규약(이름 붙은 제약, `generated always`, 공통 열·트리거, 실행 역할 권한)을 적용한다.

| 표 | 용도 | 만드는 때 |
| --- | --- | --- |
| `user_consents` | 만 14세 확인·약관·개인정보 동의 이력 | 회원 로그인 |
| `user_places` | 가게별 좋아요·저장·방문·메모(서버 저장) | 회원 기능 |
| `user_lists`, `user_list_items` | 맛집 리스트와 항목 | 회원 기능 |
| `follows` | 맛팔 | 회원 기능 |
| `reviews`, `review_edits`, `review_flags`, `review_actions` | 리뷰, 수정 이력, 신고, 숨김·임시조치 기록 | 리뷰 |
| `notifications` | 서비스 안 알림함 | 회원 기능 |
| `user_sanctions` | 쓰기 차단 | 회원 기능 |
| `address_points` | 도로명주소 위치정보 DB(좌표 보정·주소 검색) | 도로명주소 DB 신청 뒤 |
| `idempotency_keys` | `Idempotency-Key` 처리 결과(하루 보관) | 리뷰 작성 |
| `event_monthly_stats` | 행동 로그 월별 집계 | 첫 원본 삭제 전(오픈 13개월째) |

`inquiries.review_id`도 `reviews`와 함께 Phase 2에 더한다([0010](../decisions/0010-phase1-schema-migration.md)).

## 12. 검토에서 찾은 점과 제안

마이그레이션을 실제 DB에 적용하고 설계 문서·결정 기록과 대조하며 찾은 점이다. 적용한 파일은 고치지 않고 새 마이그레이션으로 처리한다. 2026-12-10 오픈 전 점검에서 1·3·6·10은 `V202612101500__schema_gap_fixes.sql`로 고쳤고, 2·4·7은 지금대로 두기로 정했다([0015](../decisions/0015-pre-launch-schema-gap-fixes.md)). 5는 `V202612101510__seed_codes_and_setting_shapes.sql`로 처리했고([0016](../decisions/0016-common-code-seeds-and-setting-shapes.md)), 9는 결정 기록 [0017](../decisions/0017-admin-ids-uptime-target-and-deploy-migrations.md)로 정했고, 8은 별도 `import_runs`·`import_run_rows` 표로 정했다([0030](../decisions/0030-bulk-import-csv.md)).

| # | 찾은 점 | 영향 | 제안 |
| --- | --- | --- | --- |
| 1 | `event_logs` 표 설명이 "API는 메모리 버퍼에 모아 몇 초마다 묶어 넣는다"고 적었지만, 설계 문서 "용량과 복원력 기준"은 "서버 메모리에 모았다가 나중에 넣지 않는다"(요청 기준 과금에서는 요청 밖 CPU가 없어 버퍼가 사라짐)로 정했다 | 구현자가 표 설명을 따르면 행동 로그가 사라진다 | **처리함.** 다음 마이그레이션에서 `comment on table app.event_logs`를 "화면이 모아 보낸 묶음을 그 요청 안에서 한 번에 넣는다"로 고친다 |
| 2 | `visits_published_check` 때문에 한 번 공개했던 근거는 `draft`로 돌아갈 때 `published_at`을 지워야 한다 | 해제 → 수정 → 다시 공개 흐름에서 "처음 공개한 시각"(48시간 기준)이 사라질 수 있다 | **지금대로 둠(0015).** 7.1처럼 `unlinked → published`를 바로 허용하는 것으로 충분하면 제약은 두고 서버 규칙으로 정리한다. 초안 단계가 꼭 필요하면 제약을 `status = 'draft' and published_at is not null`도 허용하도록 바꾼다(4단계 전에 결정) |
| 3 | `admin_audit_logs`는 3년 보관이 기준이지만 쌓기 전용 트리거 때문에 오래된 행을 지울 길이 없다 | 3년 뒤 파기 의무를 지킬 방법이 정해지지 않았다 | **처리함.** 트리거가 3년 지난 행의 DELETE만 허용한다(정리 작업은 따로 만든다). 원래 제안: 연 1회 마이그레이션 역할로 트리거를 잠시 끄고 지우는 운영 절차를 runbook에 두거나, 연도별 파티션으로 바꿔 파티션째 떼어 낸다. 3년이 되기 전(2029년)까지 정하면 된다 |
| 4 | `media_items`·`channels`는 `deleted_at`이 있는데 고유 인덱스가 부분 고유가 아니다(규약 "삭제 표시가 있는 표는 부분 고유"와 다름) | 지운 영상을 다시 등록하면 새 행이 아니라 고유 위반이 난다 | **지금대로 둠(0015).** 영상·채널은 같은 외부 번호를 새로 만들기보다 되살리는 것이 맞으므로 지금 동작을 유지하고, 결정 기록에 "예외: 외부 번호가 있는 표는 되살리기"로 남긴다. API는 409 `MEDIA_ALREADY_EXISTS`와 함께 지운 행을 되살릴지 묻는다 |
| 5 | 공통 코드 그룹 6개를 열 설명이 가리키지만 시드 데이터가 없다 | 문의 접수·제외 사유 선택이 빈 목록으로 시작한다 | **처리함.** 정책서가 정한 세 그룹을 넣었다(0016). 원래 제안: 8장의 초기 값을 문의 접수(4단계)·입력 도구(3단계) PR에서 시드 마이그레이션으로 넣는다 |
| 6 | `place_restrictions.place_id`, `inquiries.place_id`, `media_items.program_id`에 인덱스가 없다 | 공개 페이지마다 "지금 유효한 숨김이 있는가"를 묻는데, 행이 늘면 순차 조회가 된다 | **처리함.** `(place_id, ends_at)` 인덱스(부분 인덱스는 `now()` 때문에 못 씀). 원래 제안: `place_restrictions (place_id) WHERE ends_at IS NULL OR ends_at > ...`처럼 지금 유효한 조치를 찾는 인덱스를 공개 페이지 PR에서 더하고 실행 계획으로 확인한다. 나머지 둘은 데이터가 쌓인 뒤 판단한다 |
| 7 | 로그인 공식 표 마이그레이션(`V202612101460__auth_official.sql`) 주석이 "결정 기록 0009"를 가리키지만 해당 결정은 [0010](../decisions/0010-phase1-schema-migration.md)이다 | 문서 추적성 | **지금대로 둠(0015).** 적용한 파일은 고치지 않으므로 그대로 두고, 이 문서와 결정 기록 0010에서 바른 번호를 가리킨다 |
| 8 | 엑셀 일괄 등록은 60초를 넘을 수 있어 따로 돌리고 화면이 진행 상태를 묻는다(설계 문서)고 했지만, 진행 상태를 담을 곳이 없다(`sync_runs.job` 목록에 없음) | 3단계 일괄 등록의 상태 표시 | 별도 `import_runs`·`import_run_rows` 표(`V202612111400`, [0030](../decisions/0030-bulk-import-csv.md)) |
| 9 | 근거 화면·운영 API가 가리킬 식별자: `visits`·`inquiries`·`intake_queue`·`place_restrictions`에는 `public_id`가 없다 | "주소의 식별자는 `public_id`만" 규칙을 운영 API에 그대로 적용할 수 없다 | **정함(0017).** 공개 API는 `public_id`만 쓰고, 운영 API는 `public_id`가 없는 표에 한해 내부 번호를 쓰는 것으로 규칙을 좁힌다([API 명세서](api-specification.md) 3.3). M4 전에 결정 기록으로 남긴다 |
| 10 | 서비스 정책서가 문의 본문을 처리 완료일부터 5일 안에 파기하기로 확정했지만(POL-PRIV-04) 지울 작업과 기준 열이 없다(처리 완료 시각 열 없음, `updated_at`은 메모 수정에도 바뀜) | 파기를 증명할 수 없다 | **처리함.** `closed_at`·`consented_at`과 두 CHECK를 더했다. 원래 제안: `inquiries`에 `closed_at`(완료·반려 시각) 열을 더하고 정리 작업이 그 기준으로 개인 식별 칸을 비운다. 조치 근거가 된 문의는 조치가 끝날 때까지 남긴다. 서비스 정책서의 제안 `consented_at`(개인정보 수집 동의 시각, IDEA-035)도 같은 마이그레이션에 넣는다 |

## 13. 이 문서를 고치는 법

- 마이그레이션을 더하면 같은 PR에서 이 문서의 해당 장(표 목록, 상태 값, 규칙)과 부록을 고친다.
- 부록은 손으로 고치지 않고 다시 뽑는다. 마이그레이션을 적용한 DB에서 `pg_attribute`·`pg_constraint`·`pg_index`·`pg_trigger`를 읽어 Markdown 표로 만든다. 이 과정을 CI에서 자동으로 하는 도구(예: tbls, SchemaSpy)는 의존성이 늘어나므로 표가 더 늘어 손 관리가 부담될 때 도입을 검토한다.

## 부록 A. 표 정의(`app` 스키마)

마이그레이션 11개를 PostgreSQL 18.6 + PostGIS 3.6.4(`postgis/postgis:18-3.6` 이미지)에 적용해 뽑았다. "필수"는 NOT NULL이고, PostgreSQL 18이 기록하는 NOT NULL 제약(`표_열_not_null`)은 목록에서 뺐다. 설명이 비어 있는 열은 마이그레이션에 열 설명(`comment on column`)이 없는 열이고, 공통 열(`id`, `created_at` 등)은 규약대로 채웠다. 정의의 `app.` 스키마 접두어와 `::text` 형 변환 표기는 읽기 쉽게 지웠다.

### A.1 코드·설정

#### `common_codes`

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `group_code` | text | Y |  |  |
| `code` | text | Y |  |  |
| `parent_code` | text |  |  | 업태 → 업종 같은 상위 코드 |
| `sort_order` | integer | Y |  |  |
| `is_active` | boolean | Y | `true` |  |
| `created_by` | uuid |  |  | 만든 운영자(users.id) |
| `updated_by` | uuid |  |  | 마지막으로 고친 운영자(users.id) |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `common_codes_pkey` | `PRIMARY KEY (group_code, code)` |
| 외래 키 | `common_codes_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `common_codes_updated_by_fkey` | `FOREIGN KEY (updated_by) REFERENCES users(id)` |
| CHECK | `common_codes_code_check` | `CHECK (((char_length(code) >= 1) AND (char_length(code) <= 30)))` |
| CHECK | `common_codes_group_code_check` | `CHECK (((char_length(group_code) >= 1) AND (char_length(group_code) <= 30)))` |
| CHECK | `common_codes_parent_code_check` | `CHECK ((char_length(parent_code) <= 30))` |
| 트리거 | `common_codes_set_updated_at` | `before update → set_updated_at()` |

#### `common_code_labels`

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `group_code` | text | Y |  |  |
| `code` | text | Y |  |  |
| `lang` | text | Y |  | BCP 47 |
| `label` | text | Y |  |  |
| `created_by` | uuid |  |  | 만든 운영자(users.id) |
| `updated_by` | uuid |  |  | 마지막으로 고친 운영자(users.id) |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `common_code_labels_pkey` | `PRIMARY KEY (group_code, code, lang)` |
| 외래 키 | `common_code_labels_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `common_code_labels_group_code_code_fkey` | `FOREIGN KEY (group_code, code) REFERENCES common_codes(group_code, code) ON DELETE CASCADE` |
| 외래 키 | `common_code_labels_updated_by_fkey` | `FOREIGN KEY (updated_by) REFERENCES users(id)` |
| CHECK | `common_code_labels_code_check` | `CHECK (((char_length(code) >= 1) AND (char_length(code) <= 30)))` |
| CHECK | `common_code_labels_group_code_check` | `CHECK (((char_length(group_code) >= 1) AND (char_length(group_code) <= 30)))` |
| CHECK | `common_code_labels_label_check` | `CHECK (((char_length(label) >= 1) AND (char_length(label) <= 100)))` |
| CHECK | `common_code_labels_lang_check` | `CHECK (((char_length(lang) >= 1) AND (char_length(lang) <= 10)))` |
| 트리거 | `common_code_labels_set_updated_at` | `before update → set_updated_at()` |

#### `site_settings`

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `key` | text | Y |  |  |
| `value` | jsonb | Y |  | JSON 값. 키별 형식은 site_setting_value_is_valid가 검사(maintenance, operator_alert_emails, holidays). 공개 API는 코드의 공개 허용 키(maintenance)만 내보냄 |
| `created_by` | uuid |  |  | 만든 운영자(users.id) |
| `updated_by` | uuid |  |  | 마지막으로 고친 운영자(users.id) |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `site_settings_pkey` | `PRIMARY KEY (key)` |
| 외래 키 | `site_settings_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `site_settings_updated_by_fkey` | `FOREIGN KEY (updated_by) REFERENCES users(id)` |
| CHECK | `site_settings_key_check` | `CHECK (((char_length(key) >= 1) AND (char_length(key) <= 50)))` |
| CHECK | `site_settings_value_check` | `CHECK (site_setting_value_is_valid(key, value))` |
| 트리거 | `site_settings_set_updated_at` | `before update → set_updated_at()` |

#### `site_documents`

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `kind` | text | Y |  |  |
| `lang` | text | Y | `'ko'` |  |
| `version` | integer | Y |  |  |
| `body` | text | Y |  |  |
| `published_at` | timestamptz |  |  | 게시 뒤에는 고치지 않고 새 버전 |
| `effective_on` | date |  |  |  |
| `created_by` | uuid |  |  | 만든 운영자(users.id) |
| `updated_by` | uuid |  |  | 마지막으로 고친 운영자(users.id) |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `site_documents_pkey` | `PRIMARY KEY (id)` |
| 외래 키 | `site_documents_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `site_documents_updated_by_fkey` | `FOREIGN KEY (updated_by) REFERENCES users(id)` |
| CHECK | `site_documents_kind_check` | `CHECK ((kind = ANY (ARRAY['terms', 'privacy', 'review_policy', 'notice'])))` |
| CHECK | `site_documents_lang_check` | `CHECK (((char_length(lang) >= 1) AND (char_length(lang) <= 10)))` |
| CHECK | `site_documents_version_check` | `CHECK ((version >= 1))` |
| 고유 인덱스 | `site_documents_kind_lang_version_key` | `btree (kind, lang, version)` |
| 트리거 | `site_documents_set_updated_at` | `before update → set_updated_at()` |

#### `message_templates`

메일 템플릿(종류 × 채널 × 언어 × 판). 운영자가 관리자 화면에서 고침

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `code` | text | Y |  | 메일 종류(inquiry_reply, privacy_verify, daily_summary 등) |
| `channel` | text | Y | `'mail'` | 채널. 알림함·푸시는 Phase 2에 더함 |
| `lang` | text | Y | `'ko'` | BCP 47 |
| `version` | integer | Y |  |  |
| `subject` | text | Y |  |  |
| `body` | text | Y |  | {{이름}} 자리표시자. 화면은 미리보기·시험 발송 제공 |
| `published_at` | timestamptz |  |  | 게시 뒤에는 고치지 않고 새 판 |
| `created_by` | uuid |  |  | 만든 운영자(users.id) |
| `updated_by` | uuid |  |  | 마지막으로 고친 운영자(users.id) |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `message_templates_pkey` | `PRIMARY KEY (id)` |
| 외래 키 | `message_templates_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `message_templates_updated_by_fkey` | `FOREIGN KEY (updated_by) REFERENCES users(id)` |
| CHECK | `message_templates_body_check` | `CHECK (((char_length(body) >= 1) AND (char_length(body) <= 10000)))` |
| CHECK | `message_templates_channel_check` | `CHECK ((channel = 'mail'))` |
| CHECK | `message_templates_code_check` | `CHECK ((code ~ '^[a-z_]{1,40}$'))` |
| CHECK | `message_templates_lang_check` | `CHECK (((char_length(lang) >= 2) AND (char_length(lang) <= 10)))` |
| CHECK | `message_templates_subject_check` | `CHECK (((char_length(subject) >= 1) AND (char_length(subject) <= 200)))` |
| CHECK | `message_templates_version_check` | `CHECK ((version >= 1))` |
| 고유 인덱스 | `message_templates_code_channel_lang_version_key` | `btree (code, channel, lang, version)` |
| 트리거 | `message_templates_set_updated_at` | `before update → set_updated_at()` |

#### `blocked_terms`

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `kind` | text | Y |  | forbidden_phrase(화면 문구에 쓰면 안 되는 표현, 예: ○○ 추천) \| spam(제보·문의 스팸 단어) |
| `term` | text | Y |  |  |
| `note` | text |  |  |  |
| `created_by` | uuid |  |  | 만든 운영자(users.id) |
| `deleted_at` | timestamptz |  |  | 삭제 표시 시각(행은 남김) |
| `updated_by` | uuid |  |  | 마지막으로 고친 운영자(users.id) |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `blocked_terms_pkey` | `PRIMARY KEY (id)` |
| 외래 키 | `blocked_terms_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `blocked_terms_updated_by_fkey` | `FOREIGN KEY (updated_by) REFERENCES users(id)` |
| CHECK | `blocked_terms_kind_check` | `CHECK ((kind = ANY (ARRAY['forbidden_phrase', 'spam'])))` |
| CHECK | `blocked_terms_note_check` | `CHECK ((char_length(note) <= 200))` |
| CHECK | `blocked_terms_term_check` | `CHECK ((((char_length(term) >= 1) AND (char_length(term) <= 100)) AND (term IS NFC NORMALIZED)))` |
| 고유 인덱스 | `blocked_terms_kind_term_key` | `btree (kind, term) WHERE (deleted_at IS NULL)` |
| 트리거 | `blocked_terms_set_updated_at` | `before update → set_updated_at()` |

### A.2 회원·관리자

#### `users`

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | uuid | Y | `gen_random_uuid()` | 우리가 만든 회원 번호. 로그인 서비스와 무관하게 바뀌지 않음. 회원 식별은 이 번호로만 하고 이메일에 기대지 않음. 탈퇴해도 행은 남김 |
| `public_id` | text | Y |  | 주소 /u/{public_id}. 화면·공개 API에는 이것만 |
| `nickname` | text | Y |  |  |
| `locale` | text | Y | `'ko'` |  |
| `status` | text | Y | `'active'` |  |
| `withdrawn_at` | timestamptz |  |  | 탈퇴 시각. 탈퇴하면 익명화하고 행은 남김 |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `users_pkey` | `PRIMARY KEY (id)` |
| 고유 | `users_public_id_key` | `UNIQUE (public_id)` |
| CHECK | `users_locale_check` | `CHECK (((char_length(locale) >= 1) AND (char_length(locale) <= 10)))` |
| CHECK | `users_nickname_check` | `CHECK (((char_length(nickname) >= 1) AND (char_length(nickname) <= 30)))` |
| CHECK | `users_public_id_check` | `CHECK ((public_id ~ '^[a-z0-9]{10}$'))` |
| CHECK | `users_status_check` | `CHECK ((status = ANY (ARRAY['active', 'withdrawn'])))` |
| CHECK | `users_withdrawn_check` | `CHECK (((status = 'withdrawn') = (withdrawn_at IS NOT NULL)))` |
| 트리거 | `users_set_updated_at` | `before update → set_updated_at()` |

#### `user_identities`

회원 1 : 소셜 계정 N. 로그인하면 (provider, subject)로 회원을 찾는다. 같은 사람의 여러 로그인은 자동으로 합치지 않고 로그인한 상태에서 직접 연결. Phase 1은 운영자만 등록(가입 자동 생성 없음)

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `user_id` | uuid | Y |  |  |
| `provider` | text | Y |  |  |
| `subject` | text | Y |  | 그 로그인 서비스가 준 사용자 번호(OIDC sub 등). 이메일은 저장하지 않음 |
| `last_login_at` | timestamptz |  |  |  |
| `deleted_at` | timestamptz |  |  | 연결 해제·탈퇴 시각. 행은 남기고 subject는 탈퇴 때 지움 |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `user_identities_pkey` | `PRIMARY KEY (id)` |
| 외래 키 | `user_identities_user_id_fkey` | `FOREIGN KEY (user_id) REFERENCES users(id)` |
| CHECK | `user_identities_provider_check` | `CHECK ((provider = ANY (ARRAY['kakao', 'naver', 'google', 'apple'])))` |
| CHECK | `user_identities_subject_check` | `CHECK (((char_length(subject) >= 1) AND (char_length(subject) <= 255)))` |
| 고유 인덱스 | `user_identities_provider_subject_key` | `btree (provider, subject) WHERE (deleted_at IS NULL)` |
| 인덱스 | `user_identities_user_id_idx` | `btree (user_id)` |
| 트리거 | `user_identities_set_updated_at` | `before update → set_updated_at()` |

#### `roles`

역할 기반 접근 제어(RBAC)의 역할. 역할을 더하는 데 배포가 필요 없음

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `code` | text | Y |  |  |
| `name` | text | Y |  |  |
| `description` | text |  |  |  |
| `is_system` | boolean | Y | `false` | owner처럼 지우거나 권한을 뺄 수 없는 기본 역할 |
| `deleted_at` | timestamptz |  |  | 삭제 표시 시각(행은 남김) |
| `created_by` | uuid |  |  | 만든 운영자(users.id) |
| `updated_by` | uuid |  |  | 마지막으로 고친 운영자(users.id) |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `roles_pkey` | `PRIMARY KEY (code)` |
| 외래 키 | `roles_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `roles_updated_by_fkey` | `FOREIGN KEY (updated_by) REFERENCES users(id)` |
| CHECK | `roles_code_check` | `CHECK ((code ~ '^[a-z_]{1,30}$'))` |
| CHECK | `roles_description_check` | `CHECK ((char_length(description) <= 200))` |
| CHECK | `roles_name_check` | `CHECK (((char_length(name) >= 1) AND (char_length(name) <= 50)))` |
| 트리거 | `roles_set_updated_at` | `before update → set_updated_at()` |

#### `role_permissions`

역할과 권한의 연결. 바꾸면 활동 기록에 남기고 3년 보관

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `role_code` | text | Y |  |  |
| `permission` | text | Y |  | 자원.동작(Google IAM 이름 형식). 권한 목록 자체는 코드에 있고, 서버가 모르는 이름은 저장 전에 거부 |
| `created_by` | uuid |  |  | 만든 운영자(users.id) |
| `updated_by` | uuid |  |  | 마지막으로 고친 운영자(users.id) |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `role_permissions_pkey` | `PRIMARY KEY (role_code, permission)` |
| 외래 키 | `role_permissions_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `role_permissions_role_code_fkey` | `FOREIGN KEY (role_code) REFERENCES roles(code) ON DELETE CASCADE` |
| 외래 키 | `role_permissions_updated_by_fkey` | `FOREIGN KEY (updated_by) REFERENCES users(id)` |
| CHECK | `role_permissions_permission_check` | `CHECK ((permission ~ '^[a-z_]+[.][a-z_]+$'))` |
| 트리거 | `role_permissions_set_updated_at` | `before update → set_updated_at()` |

#### `admins`

관리자 지정 이력. 해제는 ends_at을 채우고, 다시 지정하면 새 행(권한 부여·말소 기록 3년 보관). 2단계 인증은 인증 장

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `user_id` | uuid | Y |  | 부분 고유: ends_at IS NULL(활성 지정은 한 사람에 하나) |
| `role_code` | text | Y |  | roles.code. 기본 역할 owner(소유자)·operator(운영자) |
| `granted_by` | uuid |  |  |  |
| `starts_at` | timestamptz | Y |  |  |
| `ends_at` | timestamptz |  |  | 관리자 해제 시각 |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `admins_pkey` | `PRIMARY KEY (id)` |
| 외래 키 | `admins_granted_by_fkey` | `FOREIGN KEY (granted_by) REFERENCES users(id)` |
| 외래 키 | `admins_role_code_fkey` | `FOREIGN KEY (role_code) REFERENCES roles(code)` |
| 외래 키 | `admins_user_id_fkey` | `FOREIGN KEY (user_id) REFERENCES users(id)` |
| CHECK | `admins_period_check` | `CHECK (((ends_at IS NULL) OR (ends_at > starts_at)))` |
| 고유 인덱스 | `admins_user_id_active_key` | `btree (user_id) WHERE (ends_at IS NULL)` |
| 트리거 | `admins_set_updated_at` | `before update → set_updated_at()` |

#### `admin_invitations`

운영자 초대([0022](../decisions/0022-operator-invitation-links.md)). 소유자가 역할과 화면 이름을 정해 만들고, 받은 사람이 링크로 소셜 로그인하면 회원·소셜 계정·관리자 지정이 생긴다. 토큰 원문은 만들 때 한 번만 보여 주고 SHA-256 해시만 둔다. 상태는 열로 계산한다: 받아들임(`accepted_at`), 취소(`revoked_at`), 만료(`expires_at <= now()`), 그 밖은 대기

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 초대 번호(운영 API에서 문자열로 씀) |
| `token_hash` | bytea | Y |  | 초대 토큰(256비트 난수)의 SHA-256 |
| `role_code` | text | Y |  | 등록될 역할 |
| `nickname` | text | Y |  | 등록될 운영자의 화면 이름(`users.nickname`). 소유자가 정함 |
| `created_by` | uuid | Y |  | 초대한 운영자. 등록 때 `admins.granted_by`와 활동 기록의 `admin_id`가 됨 |
| `expires_at` | timestamptz | Y |  | 만든 때부터 7일 |
| `accepted_at` | timestamptz |  |  | 받아들인 시각 |
| `accepted_user_id` | uuid |  |  | 등록된 회원 |
| `revoked_at` | timestamptz |  |  | 취소한 시각 |
| `revoked_by` | uuid |  |  | 취소한 운영자 |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `admin_invitations_pkey` | `PRIMARY KEY (id)` |
| 고유 | `admin_invitations_token_hash_key` | `UNIQUE (token_hash)` |
| 외래 키 | `admin_invitations_accepted_user_id_fkey` | `FOREIGN KEY (accepted_user_id) REFERENCES users(id)` |
| 외래 키 | `admin_invitations_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `admin_invitations_revoked_by_fkey` | `FOREIGN KEY (revoked_by) REFERENCES users(id)` |
| 외래 키 | `admin_invitations_role_code_fkey` | `FOREIGN KEY (role_code) REFERENCES roles(code)` |
| CHECK | `admin_invitations_accepted_check` | `CHECK (((accepted_at IS NULL) = (accepted_user_id IS NULL)))` |
| CHECK | `admin_invitations_nickname_check` | `CHECK (((char_length(nickname) >= 1) AND (char_length(nickname) <= 30)))` |
| CHECK | `admin_invitations_period_check` | `CHECK ((expires_at > created_at))` |
| CHECK | `admin_invitations_revoked_check` | `CHECK (((revoked_at IS NULL) = (revoked_by IS NULL)))` |
| CHECK | `admin_invitations_single_end_check` | `CHECK (((accepted_at IS NULL) OR (revoked_at IS NULL)))` |
| CHECK | `admin_invitations_token_hash_check` | `CHECK ((octet_length(token_hash) = 32))` |
| 트리거 | `admin_invitations_set_updated_at` | `before update → set_updated_at()` |

#### `admin_audit_logs`

관리자 접속기록(개인정보의 안전성 확보조치 기준). 쌓기만 하고 고치지 않음(트리거가 UPDATE를 거부). 3년 보관(POL-AUTH-04·POL-PRIV-10) 뒤 파기: 트리거는 occurred_at이 3년 지난 행의 DELETE만 허용. 매일 보존 잠금 버킷에 별도 백업

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `occurred_at` | timestamptz | Y |  |  |
| `admin_id` | uuid | Y |  |  |
| `action` | text | Y |  | view \| export \| publish \| skip \| hide \| temp_block \| restrict \| edit \| grant \| revoke 등. 개인정보 조회·내보내기도 남김 |
| `target_table` | text | Y |  |  |
| `target_id` | text | Y |  |  |
| `subject_user_id` | uuid |  |  | 처리한 정보주체(회원 개인정보를 다룬 경우). 고시의 접속기록 항목 |
| `client_ip` | inet | Y |  | 운영자 접속지. 고시의 접속기록 항목(정보주체인 일반 사용자 IP는 어디에도 남기지 않음) |
| `reason` | text |  |  | 내보내기·대량 조회 사유 |
| `detail` | jsonb |  |  | 고치기 전·후 값(before, after). 변경 이력 화면과 되돌리기에 씀. 개인정보 값은 넣지 않고 가림 |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `admin_audit_logs_pkey` | `PRIMARY KEY (id)` |
| 외래 키 | `admin_audit_logs_admin_id_fkey` | `FOREIGN KEY (admin_id) REFERENCES users(id)` |
| CHECK | `admin_audit_logs_action_check` | `CHECK (((char_length(action) >= 1) AND (char_length(action) <= 30)))` |
| CHECK | `admin_audit_logs_export_reason_check` | `CHECK (((action <> 'export') OR (reason IS NOT NULL)))` |
| CHECK | `admin_audit_logs_reason_check` | `CHECK (((char_length(reason) >= 1) AND (char_length(reason) <= 200)))` |
| CHECK | `admin_audit_logs_target_id_check` | `CHECK (((char_length(target_id) >= 1) AND (char_length(target_id) <= 40)))` |
| CHECK | `admin_audit_logs_target_table_check` | `CHECK (((char_length(target_table) >= 1) AND (char_length(target_table) <= 40)))` |
| 인덱스 | `admin_audit_logs_admin_id_occurred_at_idx` | `btree (admin_id, occurred_at)` |
| 인덱스 | `admin_audit_logs_subject_user_id_occurred_at_idx` | `btree (subject_user_id, occurred_at)` |
| 인덱스 | `admin_audit_logs_target_table_target_id_idx` | `btree (target_table, target_id)` |
| 트리거 | `admin_audit_logs_append_only` | `before delete or update → admin_audit_logs_guard()` |

### A.3 가게·인허가

#### `license_places`

인허가 원본 사본(폐업 포함). 매일 동기화는 source_updated_at이 바뀐 행만 갱신. geom GiST, search_key GIN(pg_trgm). Phase 2부터 영업 중이고 좌표가 있는 행으로 지도용 PMTiles(회색 점)를 만듦

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `mgmt_no` | text | Y |  | 인허가 관리번호 |
| `service_code` | text | Y |  | general_restaurant(일반음식점) \| rest_restaurant(휴게음식점) \| bakery(제과점영업) |
| `name` | text | Y |  |  |
| `search_key` | text |  | `생성: search_key(name)` | 생성 열. GIN(pg_trgm). 초성 열은 두지 않음(관리자 매칭용이라 사용자 초성 검색 대상이 아님, 행이 많아 인덱스 비용이 큼) |
| `road_address` | text |  |  |  |
| `jibun_address` | text |  |  |  |
| `category_name` | text |  |  | 업태구분명 |
| `is_open` | boolean | Y |  |  |
| `status_name` | text |  |  | 원본 영업 상태 이름 |
| `licensed_on` | date |  |  |  |
| `closed_on` | date |  |  |  |
| `geom` | geography(Point, 4326) |  |  | EPSG:5174 → 4326 |
| `source_updated_at` | timestamptz |  |  |  |
| `synced_at` | timestamptz | Y |  |  |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `license_places_pkey` | `PRIMARY KEY (mgmt_no)` |
| CHECK | `license_places_category_name_check` | `CHECK ((char_length(category_name) <= 50))` |
| CHECK | `license_places_jibun_address_check` | `CHECK ((char_length(jibun_address) <= 300))` |
| CHECK | `license_places_mgmt_no_check` | `CHECK (((char_length(mgmt_no) >= 1) AND (char_length(mgmt_no) <= 40)))` |
| CHECK | `license_places_name_check` | `CHECK ((((char_length(name) >= 1) AND (char_length(name) <= 100)) AND (name IS NFC NORMALIZED)))` |
| CHECK | `license_places_road_address_check` | `CHECK ((char_length(road_address) <= 300))` |
| CHECK | `license_places_service_code_check` | `CHECK ((service_code = ANY (ARRAY['general_restaurant', 'rest_restaurant', 'bakery'])))` |
| CHECK | `license_places_status_name_check` | `CHECK ((char_length(status_name) <= 20))` |
| 인덱스 | `license_places_geom_idx` | `gist (geom)` |
| 인덱스 | `license_places_is_open_idx` | `btree (is_open)` |
| 인덱스 | `license_places_search_key_trgm_idx` | `gin (search_key gin_trgm_ops)` |
| 트리거 | `license_places_set_updated_at` | `before update → set_updated_at()` |

#### `places`

근거·리뷰·리스트가 붙는 우리 가게. 노출 제한은 place_restrictions. 전국 식당 점은 license_places에서 그린다. geom GiST, search_key GIN(pg_trgm). license_mgmt_no는 deleted_at IS NULL 부분 고유.

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `public_id` | text | Y |  | 주소 /p/{public_id}/{slug} |
| `slug` | text | Y |  | 상호로 만든 주소용 이름. 바뀌어도 public_id로 찾음 |
| `source` | text | Y |  | license(인허가) \| manual(직접 등록) |
| `license_mgmt_no` | text |  |  | 인허가 관리번호. 직접 등록은 비움 |
| `name` | text | Y |  | 공식 상호(현지어). NFC |
| `search_key` | text |  | `생성: search_key(name)` | 생성 열: 공백·기호 뺀 소문자 상호. GIN(pg_trgm) |
| `initials_key` | text |  | `생성: hangul_initials(search_key(name))` | 생성 열: app.hangul_initials(search_key와 같은 식). 생성 열끼리는 서로 참조할 수 없어 같은 식을 씀. 한글은 초성, 나머지 글자는 그대로. GIN(pg_trgm) |
| `country_code` | text | Y | `'KR'` | ISO 3166-1 alpha-2 |
| `admin_area` | text |  |  | 시·도 / 해외 주·도 |
| `locality` | text |  |  | 시·군·구 / 해외 도시 |
| `sigungu_code` | text |  |  | 국내 시·군·구 코드 = 행정표준코드 법정동코드 앞 5자리 |
| `address` | text | Y |  | 나라별 자유 형식 |
| `geom` | geography(Point, 4326) |  |  | Point 4326 |
| `coord_source` | text |  |  |  |
| `timezone` | text | Y | `'Asia/Seoul'` |  |
| `business_type` | text |  |  | 공통 코드 business_type |
| `food_group` | text |  |  | 공통 코드 food_group |
| `status` | text | Y | `'open'` | place_status_events의 가장 최근 행으로 트리거가 맞춤. 직접 고치지 않음 |
| `status_source` | text |  |  | 트리거가 맞춤 |
| `closed_on` | date |  |  | 트리거가 맞춤 |
| `verified_at` | timestamptz |  |  | 마지막 확인일. 모든 가게에 보이고 JSON-LD dateModified와 180일 재확인 기준에 씀(인허가 대조·직접 등록 재확인·운영자 확인 때 갱신) |
| `owner_changed_on` | date |  |  | 업주가 바뀐 날. 이보다 앞선 근거에 "이전 운영자 때" 표시 |
| `deleted_at` | timestamptz |  |  | 삭제 표시 시각(행은 남김) |
| `created_by` | uuid |  |  | 만든 운영자(users.id) |
| `updated_by` | uuid |  |  | 마지막으로 고친 운영자(users.id) |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `places_pkey` | `PRIMARY KEY (id)` |
| 고유 | `places_public_id_key` | `UNIQUE (public_id)` |
| 외래 키 | `places_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `places_license_mgmt_no_fkey` | `FOREIGN KEY (license_mgmt_no) REFERENCES license_places(mgmt_no)` |
| 외래 키 | `places_updated_by_fkey` | `FOREIGN KEY (updated_by) REFERENCES users(id)` |
| CHECK | `places_address_check` | `CHECK (((char_length(address) >= 1) AND (char_length(address) <= 300)))` |
| CHECK | `places_admin_area_check` | `CHECK ((char_length(admin_area) <= 50))` |
| CHECK | `places_business_type_check` | `CHECK ((char_length(business_type) <= 30))` |
| CHECK | `places_coord_source_check` | `CHECK ((coord_source = ANY (ARRAY['license', 'juso', 'nominatim', 'manual'])))` |
| CHECK | `places_country_code_check` | `CHECK ((country_code ~ '^[A-Z]{2}$'))` |
| CHECK | `places_food_group_check` | `CHECK ((char_length(food_group) <= 30))` |
| CHECK | `places_license_mgmt_no_check` | `CHECK ((char_length(license_mgmt_no) <= 40))` |
| CHECK | `places_locality_check` | `CHECK ((char_length(locality) <= 50))` |
| CHECK | `places_name_check` | `CHECK ((((char_length(name) >= 1) AND (char_length(name) <= 100)) AND (name IS NFC NORMALIZED)))` |
| CHECK | `places_public_id_check` | `CHECK ((public_id ~ '^[a-z0-9]{10}$'))` |
| CHECK | `places_sigungu_code_check` | `CHECK ((sigungu_code ~ '^[0-9]{5}$'))` |
| CHECK | `places_slug_check` | `CHECK (((char_length(slug) >= 1) AND (char_length(slug) <= 120)))` |
| CHECK | `places_source_check` | `CHECK ((source = ANY (ARRAY['license', 'manual'])))` |
| CHECK | `places_status_check` | `CHECK ((status = ANY (ARRAY['open', 'closed', 'unknown'])))` |
| CHECK | `places_status_source_check` | `CHECK ((status_source = ANY (ARRAY['license', 'submission', 'admin'])))` |
| CHECK | `places_timezone_check` | `CHECK (((char_length(timezone) >= 1) AND (char_length(timezone) <= 40)))` |
| 인덱스 | `places_country_code_admin_area_locality_idx` | `btree (country_code, admin_area, locality)` |
| 인덱스 | `places_geom_idx` | `gist (geom)` |
| 인덱스 | `places_initials_key_trgm_idx` | `gin (initials_key gin_trgm_ops)` |
| 고유 인덱스 | `places_license_mgmt_no_key` | `btree (license_mgmt_no) WHERE (deleted_at IS NULL)` |
| 인덱스 | `places_search_key_trgm_idx` | `gin (search_key gin_trgm_ops)` |
| 인덱스 | `places_status_idx` | `btree (status)` |
| 트리거 | `places_set_updated_at` | `before update → set_updated_at()` |

#### `place_names`

검색은 places.name과 이 표를 함께 본다(GIN pg_trgm)

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `place_id` | bigint | Y |  |  |
| `name` | text | Y |  |  |
| `search_key` | text |  | `생성: search_key(name)` | 생성 열. GIN(pg_trgm) |
| `initials_key` | text |  | `생성: hangul_initials(search_key(name))` | 생성 열: app.hangul_initials(search_key와 같은 식). 생성 열끼리는 서로 참조할 수 없어 같은 식을 씀. 한글은 초성, 나머지 글자는 그대로. GIN(pg_trgm) |
| `kind` | text | Y |  | alias(간판·줄임말) \| translation(번역 이름) |
| `lang` | text |  |  | BCP 47. 번역 이름일 때 |
| `created_by` | uuid |  |  | 만든 운영자(users.id) |
| `updated_by` | uuid |  |  | 마지막으로 고친 운영자(users.id) |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `place_names_pkey` | `PRIMARY KEY (id)` |
| 외래 키 | `place_names_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `place_names_place_id_fkey` | `FOREIGN KEY (place_id) REFERENCES places(id) ON DELETE CASCADE` |
| 외래 키 | `place_names_updated_by_fkey` | `FOREIGN KEY (updated_by) REFERENCES users(id)` |
| CHECK | `place_names_kind_check` | `CHECK ((kind = ANY (ARRAY['alias', 'translation'])))` |
| CHECK | `place_names_lang_check` | `CHECK ((char_length(lang) <= 10))` |
| CHECK | `place_names_name_check` | `CHECK ((((char_length(name) >= 1) AND (char_length(name) <= 100)) AND (name IS NFC NORMALIZED)))` |
| 인덱스 | `place_names_initials_key_trgm_idx` | `gin (initials_key gin_trgm_ops)` |
| 고유 인덱스 | `place_names_place_id_kind_name_key` | `btree (place_id, kind, name)` |
| 인덱스 | `place_names_search_key_trgm_idx` | `gin (search_key gin_trgm_ops)` |
| 트리거 | `place_names_set_updated_at` | `before update → set_updated_at()` |

#### `place_hours`

가게 시간대(places.timezone) 기준

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `place_id` | bigint | Y |  |  |
| `weekday` | smallint | Y |  | ISO 8601: 1=월 ~ 7=일(PostgreSQL isodow, Java DayOfWeek). 한 요일에 시간대 여러 개 가능 |
| `opens_at` | time |  |  |  |
| `closes_at` | time |  |  |  |
| `closes_next_day` | boolean | Y | `false` | 자정 넘어 닫음 |
| `is_day_off` | boolean | Y | `false` |  |
| `memo` | text |  |  | 브레이크 타임 등 |
| `created_by` | uuid |  |  | 만든 운영자(users.id) |
| `updated_by` | uuid |  |  | 마지막으로 고친 운영자(users.id) |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `place_hours_pkey` | `PRIMARY KEY (id)` |
| 외래 키 | `place_hours_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `place_hours_place_id_fkey` | `FOREIGN KEY (place_id) REFERENCES places(id) ON DELETE CASCADE` |
| 외래 키 | `place_hours_updated_by_fkey` | `FOREIGN KEY (updated_by) REFERENCES users(id)` |
| CHECK | `place_hours_memo_check` | `CHECK ((char_length(memo) <= 200))` |
| CHECK | `place_hours_time_check` | `CHECK (((is_day_off AND (opens_at IS NULL) AND (closes_at IS NULL)) OR ((NOT is_day_off) AND (opens_at IS NOT NULL) AND (closes_at IS NOT NULL) AND (closes_next_day OR (closes_at > opens_at)))))` |
| CHECK | `place_hours_weekday_check` | `CHECK (((weekday >= 1) AND (weekday <= 7)))` |
| 인덱스 | `place_hours_place_id_weekday_idx` | `btree (place_id, weekday)` |
| 트리거 | `place_hours_set_updated_at` | `before update → set_updated_at()` |

#### `place_links`

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `place_id` | bigint | Y |  |  |
| `kind` | text | Y |  |  |
| `service` | text | Y |  |  |
| `external_id` | text |  |  | 카카오 장소 ID 등(링크용으로만 저장) |
| `url` | text | Y |  | https, 서비스별 도메인만 |
| `created_by` | uuid |  |  | 만든 운영자(users.id) |
| `updated_by` | uuid |  |  | 마지막으로 고친 운영자(users.id) |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `place_links_pkey` | `PRIMARY KEY (id)` |
| 외래 키 | `place_links_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `place_links_place_id_fkey` | `FOREIGN KEY (place_id) REFERENCES places(id) ON DELETE CASCADE` |
| 외래 키 | `place_links_updated_by_fkey` | `FOREIGN KEY (updated_by) REFERENCES users(id)` |
| CHECK | `place_links_external_id_check` | `CHECK ((char_length(external_id) <= 60))` |
| CHECK | `place_links_kind_check` | `CHECK ((kind = ANY (ARRAY['map', 'booking', 'delivery', 'official', 'sns'])))` |
| CHECK | `place_links_service_check` | `CHECK ((service = ANY (ARRAY['kakao_map', 'naver_map', 'google_maps', 'naver_booking', 'catchtable', 'baemin', 'coupangeats', 'website', 'instagram'])))` |
| CHECK | `place_links_url_check` | `CHECK (((char_length(url) >= 1) AND (char_length(url) <= 500)))` |
| 고유 인덱스 | `place_links_place_id_service_key` | `btree (place_id, service)` |
| 트리거 | `place_links_set_updated_at` | `before update → set_updated_at()` |

#### `place_license_candidates`

매일 동기화가 만든 연결 후보. 자동으로 합치지 않고 관리자가 확인

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `place_id` | bigint | Y |  | 직접 등록 가게 |
| `mgmt_no` | text | Y |  |  |
| `match_reason` | text |  |  |  |
| `status` | text | Y | `'pending'` |  |
| `decided_by` | uuid |  |  |  |
| `decided_at` | timestamptz |  |  |  |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `place_license_candidates_pkey` | `PRIMARY KEY (id)` |
| 외래 키 | `place_license_candidates_decided_by_fkey` | `FOREIGN KEY (decided_by) REFERENCES users(id)` |
| 외래 키 | `place_license_candidates_mgmt_no_fkey` | `FOREIGN KEY (mgmt_no) REFERENCES license_places(mgmt_no)` |
| 외래 키 | `place_license_candidates_place_id_fkey` | `FOREIGN KEY (place_id) REFERENCES places(id) ON DELETE CASCADE` |
| CHECK | `place_license_candidates_match_reason_check` | `CHECK ((char_length(match_reason) <= 50))` |
| CHECK | `place_license_candidates_mgmt_no_check` | `CHECK (((char_length(mgmt_no) >= 1) AND (char_length(mgmt_no) <= 40)))` |
| CHECK | `place_license_candidates_status_check` | `CHECK ((status = ANY (ARRAY['pending', 'linked', 'rejected'])))` |
| 고유 인덱스 | `place_license_candidates_place_id_mgmt_no_key` | `btree (place_id, mgmt_no)` |
| 트리거 | `place_license_candidates_set_updated_at` | `before update → set_updated_at()` |

#### `place_status_events`

가게 영업 상태의 이력(폐업·이전 판정의 근거). 쌓기만 하고 고치지 않음. places.status·status_source·closed_on은 이 표의 가장 최근 행(observed_on, id 순)으로 트리거가 맞춤

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `place_id` | bigint | Y |  |  |
| `status` | text | Y |  |  |
| `source` | text | Y |  | license(인허가 동기화) \| submission(제보 확인) \| admin(운영자 확인) |
| `observed_on` | date | Y |  | 그 상태를 확인한 날(폐업이면 폐업일) |
| `evidence` | text |  |  | 근거: 인허가 관리번호·변경일, 공식 SNS 주소, 문의 번호 등 |
| `inquiry_id` | bigint |  |  |  |
| `sync_run_id` | bigint |  |  | 인허가 동기화가 만든 행이면 실행 기록 |
| `created_by` | uuid |  |  | 운영자가 확인한 행이면 운영자 |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `place_status_events_pkey` | `PRIMARY KEY (id)` |
| 외래 키 | `place_status_events_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `place_status_events_inquiry_id_fkey` | `FOREIGN KEY (inquiry_id) REFERENCES inquiries(id)` |
| 외래 키 | `place_status_events_place_id_fkey` | `FOREIGN KEY (place_id) REFERENCES places(id)` |
| 외래 키 | `place_status_events_sync_run_id_fkey` | `FOREIGN KEY (sync_run_id) REFERENCES sync_runs(id)` |
| CHECK | `place_status_events_evidence_check` | `CHECK ((char_length(evidence) <= 300))` |
| CHECK | `place_status_events_source_check` | `CHECK ((source = ANY (ARRAY['license', 'submission', 'admin'])))` |
| CHECK | `place_status_events_status_check` | `CHECK ((status = ANY (ARRAY['open', 'closed', 'unknown'])))` |
| 인덱스 | `place_status_events_place_id_observed_on_id_idx` | `btree (place_id, observed_on, id)` |
| 트리거 | `place_status_events_append_only` | `before delete or update → reject_change()` |
| 트리거 | `place_status_events_sync` | `after insert → sync_place_status()` |

### A.4 콘텐츠·근거

#### `platforms`

플랫폼 목록. 링크 해석 규칙은 코드(플랫폼별 parser와 테스트)에 둔다. Phase 1은 youtube 한 줄

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `code` | text | Y |  | youtube, instagram, tiktok, naver_clip, xiaohongshu ... |
| `name` | text | Y |  |  |
| `category` | text | Y |  |  |
| `home_url` | text |  |  |  |
| `status` | text | Y | `'active'` |  |
| `ended_on` | date |  |  | 서비스 종료일. 종료돼도 기록은 남김 |
| `terms_checked_on` | date |  |  | 임베드·저장 약관을 마지막으로 확인한 날 |
| `sort_order` | integer | Y | `0` |  |
| `created_by` | uuid |  |  | 만든 운영자(users.id) |
| `updated_by` | uuid |  |  | 마지막으로 고친 운영자(users.id) |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `platforms_pkey` | `PRIMARY KEY (code)` |
| 외래 키 | `platforms_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `platforms_updated_by_fkey` | `FOREIGN KEY (updated_by) REFERENCES users(id)` |
| CHECK | `platforms_category_check` | `CHECK ((category = ANY (ARRAY['video', 'social', 'streaming', 'blog', 'broadcast', 'ott', 'podcast', 'web'])))` |
| CHECK | `platforms_code_check` | `CHECK (((char_length(code) >= 1) AND (char_length(code) <= 20)))` |
| CHECK | `platforms_home_url_check` | `CHECK ((char_length(home_url) <= 200))` |
| CHECK | `platforms_name_check` | `CHECK (((char_length(name) >= 1) AND (char_length(name) <= 50)))` |
| CHECK | `platforms_status_check` | `CHECK ((status = ANY (ARRAY['active', 'ended'])))` |
| 트리거 | `platforms_set_updated_at` | `before update → set_updated_at()` |

#### `people`

출연자(유튜버·인플루언서·방송인·게스트). 한 사람이 여러 플랫폼 채널을 가짐

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `public_id` | text | Y |  | 주소 /c/{public_id}/{slug} (출연자 페이지) |
| `slug` | text | Y |  |  |
| `name` | text | Y |  |  |
| `deleted_at` | timestamptz |  |  | 삭제 표시 시각(행은 남김) |
| `created_by` | uuid |  |  | 만든 운영자(users.id) |
| `updated_by` | uuid |  |  | 마지막으로 고친 운영자(users.id) |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |
| `visibility` | text | Y | `'public'` | public(공개) \| noindex(페이지는 두고 검색엔진에서 뺌, robots noindex) \| hidden(페이지를 내림, 공개 API에서 404). 가게 페이지의 근거 문장은 사실 서술이라 남김(POL-NAME-07) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `people_pkey` | `PRIMARY KEY (id)` |
| 고유 | `people_public_id_key` | `UNIQUE (public_id)` |
| 외래 키 | `people_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `people_updated_by_fkey` | `FOREIGN KEY (updated_by) REFERENCES users(id)` |
| CHECK | `people_name_check` | `CHECK ((((char_length(name) >= 1) AND (char_length(name) <= 50)) AND (name IS NFC NORMALIZED)))` |
| CHECK | `people_public_id_check` | `CHECK ((public_id ~ '^[a-z0-9]{10}$'))` |
| CHECK | `people_slug_check` | `CHECK (((char_length(slug) >= 1) AND (char_length(slug) <= 80)))` |
| CHECK | `people_visibility_check` | `CHECK ((visibility = ANY (ARRAY['public', 'noindex', 'hidden'])))` |
| 트리거 | `people_set_updated_at` | `before update → set_updated_at()` |

#### `channels`

유튜브 채널, 인스타그램·틱톡 계정, 블로그, 방송 채널, 매체

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `platform_code` | text | Y |  |  |
| `external_id` | text |  |  | 플랫폼의 채널·계정 ID |
| `handle` | text |  |  | @핸들, 방송사·매체 이름 |
| `name` | text | Y |  |  |
| `owner_person_id` | bigint |  |  | 채널 대표 출연자(선택) |
| `deleted_at` | timestamptz |  |  | 삭제 표시 시각(행은 남김) |
| `created_by` | uuid |  |  | 만든 운영자(users.id) |
| `updated_by` | uuid |  |  | 마지막으로 고친 운영자(users.id) |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `channels_pkey` | `PRIMARY KEY (id)` |
| 외래 키 | `channels_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `channels_owner_person_id_fkey` | `FOREIGN KEY (owner_person_id) REFERENCES people(id)` |
| 외래 키 | `channels_platform_code_fkey` | `FOREIGN KEY (platform_code) REFERENCES platforms(code)` |
| 외래 키 | `channels_updated_by_fkey` | `FOREIGN KEY (updated_by) REFERENCES users(id)` |
| CHECK | `channels_external_id_check` | `CHECK ((char_length(external_id) <= 100))` |
| CHECK | `channels_handle_check` | `CHECK ((char_length(handle) <= 100))` |
| CHECK | `channels_name_check` | `CHECK ((((char_length(name) >= 1) AND (char_length(name) <= 100)) AND (name IS NFC NORMALIZED)))` |
| CHECK | `channels_platform_code_check` | `CHECK (((char_length(platform_code) >= 1) AND (char_length(platform_code) <= 20)))` |
| 고유 인덱스 | `channels_platform_code_external_id_key` | `btree (platform_code, external_id)` |
| 트리거 | `channels_set_updated_at` | `before update → set_updated_at()` |

#### `programs`

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `channel_id` | bigint | Y |  |  |
| `name` | text | Y |  | 코너·시리즈·방송 프로그램 이름 |
| `deleted_at` | timestamptz |  |  | 삭제 표시 시각(행은 남김) |
| `created_by` | uuid |  |  | 만든 운영자(users.id) |
| `updated_by` | uuid |  |  | 마지막으로 고친 운영자(users.id) |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `programs_pkey` | `PRIMARY KEY (id)` |
| 외래 키 | `programs_channel_id_fkey` | `FOREIGN KEY (channel_id) REFERENCES channels(id)` |
| 외래 키 | `programs_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `programs_updated_by_fkey` | `FOREIGN KEY (updated_by) REFERENCES users(id)` |
| CHECK | `programs_name_check` | `CHECK ((((char_length(name) >= 1) AND (char_length(name) <= 100)) AND (name IS NFC NORMALIZED)))` |
| 트리거 | `programs_set_updated_at` | `before update → set_updated_at()` |

#### `program_hosts`

프로그램 고정 출연자

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `program_id` | bigint | Y |  |  |
| `person_id` | bigint | Y |  |  |
| `created_by` | uuid |  |  | 만든 운영자(users.id) |
| `updated_by` | uuid |  |  | 마지막으로 고친 운영자(users.id) |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `program_hosts_pkey` | `PRIMARY KEY (program_id, person_id)` |
| 외래 키 | `program_hosts_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `program_hosts_person_id_fkey` | `FOREIGN KEY (person_id) REFERENCES people(id)` |
| 외래 키 | `program_hosts_program_id_fkey` | `FOREIGN KEY (program_id) REFERENCES programs(id) ON DELETE CASCADE` |
| 외래 키 | `program_hosts_updated_by_fkey` | `FOREIGN KEY (updated_by) REFERENCES users(id)` |
| 트리거 | `program_hosts_set_updated_at` | `before update → set_updated_at()` |

#### `media_items`

근거의 출처 콘텐츠(Phase 1은 YouTube 영상). API 수치(조회수 등)는 저장하지 않음

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `public_id` | text | Y |  | 주소 /v/{public_id} (이 콘텐츠 속 맛집) |
| `platform_code` | text | Y |  |  |
| `channel_id` | bigint | Y |  |  |
| `program_id` | bigint |  |  |  |
| `external_id` | text |  |  | 플랫폼의 콘텐츠 ID(영상 번호, 게시물 코드 등) |
| `url` | text | Y |  | 정규화한 원본 주소 |
| `title` | text |  |  | 사람이 확인해 입력. 없는 플랫폼은 비움 |
| `published_on` | date | Y |  |  |
| `is_sponsored` | boolean | Y | `false` | 콘텐츠에 보이는 광고 표시만 근거 |
| `sponsor_note` | text |  |  |  |
| `link_status` | text | Y | `'ok'` |  |
| `link_checked_at` | timestamptz |  |  |  |
| `status` | text | Y | `'draft'` | 영상 단위 입력 상태. draft(입력 중) \| done(입력 끝) \| skipped(영상 전체 제외: 해외, 이해관계 등). 공개는 근거(visits.status) 단위 |
| `skip_reason` | text |  |  | skipped일 때. 공통 코드 skip_reason |
| `skip_note` | text |  |  |  |
| `deleted_at` | timestamptz |  |  | 삭제 표시 시각(행은 남김) |
| `created_by` | uuid |  |  | 만든 운영자(users.id) |
| `updated_by` | uuid |  |  | 마지막으로 고친 운영자(users.id) |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `media_items_pkey` | `PRIMARY KEY (id)` |
| 고유 | `media_items_public_id_key` | `UNIQUE (public_id)` |
| 외래 키 | `media_items_channel_id_fkey` | `FOREIGN KEY (channel_id) REFERENCES channels(id)` |
| 외래 키 | `media_items_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `media_items_platform_code_fkey` | `FOREIGN KEY (platform_code) REFERENCES platforms(code)` |
| 외래 키 | `media_items_program_id_fkey` | `FOREIGN KEY (program_id) REFERENCES programs(id)` |
| 외래 키 | `media_items_updated_by_fkey` | `FOREIGN KEY (updated_by) REFERENCES users(id)` |
| CHECK | `media_items_external_id_check` | `CHECK ((char_length(external_id) <= 100))` |
| CHECK | `media_items_link_status_check` | `CHECK ((link_status = ANY (ARRAY['ok', 'private', 'removed', 'platform_ended'])))` |
| CHECK | `media_items_platform_code_check` | `CHECK (((char_length(platform_code) >= 1) AND (char_length(platform_code) <= 20)))` |
| CHECK | `media_items_public_id_check` | `CHECK ((public_id ~ '^[a-z0-9]{10}$'))` |
| CHECK | `media_items_skip_note_check` | `CHECK ((char_length(skip_note) <= 300))` |
| CHECK | `media_items_skip_reason_check` | `CHECK ((char_length(skip_reason) <= 30))` |
| CHECK | `media_items_sponsor_note_check` | `CHECK ((char_length(sponsor_note) <= 200))` |
| CHECK | `media_items_status_check` | `CHECK ((status = ANY (ARRAY['draft', 'done', 'skipped'])))` |
| CHECK | `media_items_title_check` | `CHECK ((char_length(title) <= 300))` |
| CHECK | `media_items_url_check` | `CHECK (((char_length(url) >= 1) AND (char_length(url) <= 500)))` |
| 인덱스 | `media_items_channel_id_published_on_idx` | `btree (channel_id, published_on)` |
| 고유 인덱스 | `media_items_platform_code_external_id_key` | `btree (platform_code, external_id)` |
| 인덱스 | `media_items_status_published_on_idx` | `btree (status, published_on)` |
| 트리거 | `media_items_set_updated_at` | `before update → set_updated_at()` |

#### `media_people`

콘텐츠별 출연자. 없으면 프로그램 고정 출연자 → 채널 대표 순

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `media_item_id` | bigint | Y |  |  |
| `person_id` | bigint | Y |  |  |
| `role` | text | Y | `'host'` |  |
| `created_by` | uuid |  |  | 만든 운영자(users.id) |
| `updated_by` | uuid |  |  | 마지막으로 고친 운영자(users.id) |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `media_people_pkey` | `PRIMARY KEY (media_item_id, person_id)` |
| 외래 키 | `media_people_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `media_people_media_item_id_fkey` | `FOREIGN KEY (media_item_id) REFERENCES media_items(id) ON DELETE CASCADE` |
| 외래 키 | `media_people_person_id_fkey` | `FOREIGN KEY (person_id) REFERENCES people(id)` |
| 외래 키 | `media_people_updated_by_fkey` | `FOREIGN KEY (updated_by) REFERENCES users(id)` |
| CHECK | `media_people_role_check` | `CHECK ((role = ANY (ARRAY['host', 'guest'])))` |
| 트리거 | `media_people_set_updated_at` | `before update → set_updated_at()` |

#### `visits`

근거 = 콘텐츠에 나온 가게(다녀감). 가게 1 : 근거 N, 콘텐츠 1 : 가게 N. 공개·제외·해제는 근거마다 정함(영상 하나의 가게 중 일부만 공개 가능). 해제는 지우지 않고 unlinked

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `place_id` | bigint | Y |  |  |
| `media_item_id` | bigint | Y |  |  |
| `scene_sec` | integer |  |  | 가게가 나오는 시각(초) |
| `summary` | text |  |  | 관리자가 쓴 한 줄 요약(먹은 메뉴·소개 내용). 영상 내용을 옮겨 적지 않음 |
| `submitted_by` | uuid |  |  | 근거를 제보한 회원(공개 시 "제보: 닉네임") |
| `note` | text |  |  |  |
| `status` | text | Y | `'draft'` | draft \| published(공개) \| skipped(이 가게만 제외: 특정 불가 등) \| unlinked(연결 오류로 해제) |
| `skip_reason` | text |  |  | skipped·unlinked일 때. 공통 코드 skip_reason |
| `published_at` | timestamptz |  |  | 처음 공개한 시각(새 영상 48시간 기준을 잼) |
| `deleted_at` | timestamptz |  |  | 삭제 표시 시각(행은 남김) |
| `created_by` | uuid |  |  | 만든 운영자(users.id) |
| `updated_by` | uuid |  |  | 마지막으로 고친 운영자(users.id) |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `visits_pkey` | `PRIMARY KEY (id)` |
| 외래 키 | `visits_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `visits_media_item_id_fkey` | `FOREIGN KEY (media_item_id) REFERENCES media_items(id)` |
| 외래 키 | `visits_place_id_fkey` | `FOREIGN KEY (place_id) REFERENCES places(id)` |
| 외래 키 | `visits_submitted_by_fkey` | `FOREIGN KEY (submitted_by) REFERENCES users(id)` |
| 외래 키 | `visits_updated_by_fkey` | `FOREIGN KEY (updated_by) REFERENCES users(id)` |
| CHECK | `visits_note_check` | `CHECK ((char_length(note) <= 300))` |
| CHECK | `visits_published_check` | `CHECK ((((status = 'published') = (published_at IS NOT NULL)) OR (status = ANY (ARRAY['unlinked', 'skipped']))))` |
| CHECK | `visits_scene_sec_check` | `CHECK (((scene_sec IS NULL) OR (scene_sec >= 0)))` |
| CHECK | `visits_skip_reason_check` | `CHECK ((char_length(skip_reason) <= 30))` |
| CHECK | `visits_skip_reason_required_check` | `CHECK (((status <> ALL (ARRAY['skipped', 'unlinked'])) OR (skip_reason IS NOT NULL)))` |
| CHECK | `visits_status_check` | `CHECK ((status = ANY (ARRAY['draft', 'published', 'skipped', 'unlinked'])))` |
| CHECK | `visits_summary_check` | `CHECK ((char_length(summary) <= 200))` |
| 인덱스 | `visits_media_item_id_idx` | `btree (media_item_id)` |
| 고유 인덱스 | `visits_place_id_media_item_id_key` | `btree (place_id, media_item_id) WHERE (deleted_at IS NULL)` |
| 인덱스 | `visits_place_id_status_idx` | `btree (place_id, status)` |
| 트리거 | `visits_set_updated_at` | `before update → set_updated_at()` |

#### `visit_menus`

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `visit_id` | bigint | Y |  |  |
| `name` | text | Y |  |  |
| `size_code` | text |  |  | 공통 코드 menu_size |
| `sort_order` | integer | Y | `0` |  |
| `created_by` | uuid |  |  | 만든 운영자(users.id) |
| `updated_by` | uuid |  |  | 마지막으로 고친 운영자(users.id) |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `visit_menus_pkey` | `PRIMARY KEY (id)` |
| 외래 키 | `visit_menus_created_by_fkey` | `FOREIGN KEY (created_by) REFERENCES users(id)` |
| 외래 키 | `visit_menus_updated_by_fkey` | `FOREIGN KEY (updated_by) REFERENCES users(id)` |
| 외래 키 | `visit_menus_visit_id_fkey` | `FOREIGN KEY (visit_id) REFERENCES visits(id) ON DELETE CASCADE` |
| CHECK | `visit_menus_name_check` | `CHECK ((((char_length(name) >= 1) AND (char_length(name) <= 100)) AND (name IS NFC NORMALIZED)))` |
| CHECK | `visit_menus_size_code_check` | `CHECK ((char_length(size_code) <= 10))` |
| 트리거 | `visit_menus_set_updated_at` | `before update → set_updated_at()` |

### A.5 운영

#### `intake_queue`

근거 입력 대기열. 휴대폰 공유·붙여넣기로 모으고 데스크톱에서 입력

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `url` | text | Y |  | 모아 둔 콘텐츠 주소(정규화) |
| `platform_code` | text |  |  | 주소 규칙으로 알아낸 플랫폼 |
| `external_id` | text |  |  |  |
| `status` | text | Y | `'waiting'` |  |
| `source` | text | Y |  | admin \| member(회원 제보) |
| `submitted_by` | uuid | Y |  | 넣은 사람(관리자도 회원) |
| `inquiry_id` | bigint |  |  | 회원 제보 문의에서 왔으면 |
| `claimed_by` | uuid |  |  | 입력 중인 관리자. 30분 저장 없으면 풀림 |
| `claimed_at` | timestamptz |  |  |  |
| `media_item_id` | bigint |  |  | 입력을 시작하면 연결 |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `intake_queue_pkey` | `PRIMARY KEY (id)` |
| 외래 키 | `intake_queue_claimed_by_fkey` | `FOREIGN KEY (claimed_by) REFERENCES users(id)` |
| 외래 키 | `intake_queue_inquiry_id_fkey` | `FOREIGN KEY (inquiry_id) REFERENCES inquiries(id)` |
| 외래 키 | `intake_queue_media_item_id_fkey` | `FOREIGN KEY (media_item_id) REFERENCES media_items(id)` |
| 외래 키 | `intake_queue_platform_code_fkey` | `FOREIGN KEY (platform_code) REFERENCES platforms(code)` |
| 외래 키 | `intake_queue_submitted_by_fkey` | `FOREIGN KEY (submitted_by) REFERENCES users(id)` |
| CHECK | `intake_queue_claim_check` | `CHECK (((claimed_by IS NULL) = (claimed_at IS NULL)))` |
| CHECK | `intake_queue_external_id_check` | `CHECK ((char_length(external_id) <= 100))` |
| CHECK | `intake_queue_platform_code_check` | `CHECK ((char_length(platform_code) <= 20))` |
| CHECK | `intake_queue_source_check` | `CHECK ((source = ANY (ARRAY['admin', 'member'])))` |
| CHECK | `intake_queue_status_check` | `CHECK ((status = ANY (ARRAY['waiting', 'in_progress', 'published', 'skipped'])))` |
| CHECK | `intake_queue_url_check` | `CHECK (((char_length(url) >= 1) AND (char_length(url) <= 500)))` |
| 인덱스 | `intake_queue_platform_code_external_id_idx` | `btree (platform_code, external_id)` |
| 인덱스 | `intake_queue_status_id_idx` | `btree (status, id)` |
| 트리거 | `intake_queue_set_updated_at` | `before update → set_updated_at()` |

#### `inquiries`

제보와 가게 관계자 문의를 한 표로. 개인정보 요청은 privacy_kind가 있는 행이고 접수일부터 10일 안이 기한(due_on). IP는 저장하지 않음

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `place_id` | bigint |  |  | 가게 관련이면 가게 |
| `requester_type` | text | Y |  | visitor(비로그인) \| member \| owner(가게 관계자) |
| `user_id` | uuid |  |  | 로그인한 회원이면 |
| `type_code` | text | Y |  | 공통 코드 inquiry_type: 정보 오류, 근거 연결 오류, 리뷰 삭제 요청, 조작 신고, 순위 이의, 노출 제외 요청, 권리자 요청(출연자·소속사), 광고 문의, 영상 제보, 서비스 제보, 개인정보 요청(열람·정정·삭제·처리정지, 10일 이내) |
| `body` | text | Y |  |  |
| `link_url` | text |  |  | 허용 사이트 주소만 |
| `reply_email` | text |  |  | 회신용. reply_email_purge_on에 지움 |
| `reply_email_purge_on` | date |  |  |  |
| `privacy_kind` | text |  |  | 개인정보 요청이면 열람·정정·삭제·처리정지 |
| `verified_at` | timestamptz |  |  | 개인정보 요청 본인 확인 시각(회신 이메일 확인 링크, Phase 2는 로그인 세션) |
| `status` | text | Y | `'new'` |  |
| `due_on` | date |  |  | 유형별 목표 기한 |
| `admin_memo` | text |  |  |  |
| `handled_by` | uuid |  |  |  |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |
| `consented_at` | timestamptz |  |  | 회신 이메일 수집·이용 동의 시각(개인정보 보호법 제15조). 회신 이메일이 있으면 필수 |
| `closed_at` | timestamptz |  |  | 처리 완료·반려 시각. 정리 작업이 이 시각부터 5일 안에 개인 식별 칸을 비움(POL-PRIV-04). 다시 열면 비움 |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `inquiries_pkey` | `PRIMARY KEY (id)` |
| 외래 키 | `inquiries_handled_by_fkey` | `FOREIGN KEY (handled_by) REFERENCES users(id)` |
| 외래 키 | `inquiries_place_id_fkey` | `FOREIGN KEY (place_id) REFERENCES places(id)` |
| 외래 키 | `inquiries_user_id_fkey` | `FOREIGN KEY (user_id) REFERENCES users(id)` |
| CHECK | `inquiries_admin_memo_check` | `CHECK ((char_length(admin_memo) <= 500))` |
| CHECK | `inquiries_body_check` | `CHECK (((char_length(body) >= 1) AND (char_length(body) <= 1000)))` |
| CHECK | `inquiries_closed_at_check` | `CHECK (((status = ANY (ARRAY['done', 'rejected'])) = (closed_at IS NOT NULL)))` |
| CHECK | `inquiries_link_url_check` | `CHECK ((char_length(link_url) <= 500))` |
| CHECK | `inquiries_privacy_due_check` | `CHECK (((privacy_kind IS NULL) OR (due_on IS NOT NULL)))` |
| CHECK | `inquiries_privacy_kind_check` | `CHECK ((privacy_kind = ANY (ARRAY['access', 'correction', 'deletion', 'suspension'])))` |
| CHECK | `inquiries_reply_email_check` | `CHECK ((char_length(reply_email) <= 254))` |
| CHECK | `inquiries_reply_email_consent_check` | `CHECK (((reply_email IS NULL) OR (consented_at IS NOT NULL)))` |
| CHECK | `inquiries_requester_type_check` | `CHECK ((requester_type = ANY (ARRAY['visitor', 'member', 'owner'])))` |
| CHECK | `inquiries_status_check` | `CHECK ((status = ANY (ARRAY['new', 'in_progress', 'done', 'rejected'])))` |
| CHECK | `inquiries_type_code_check` | `CHECK (((char_length(type_code) >= 1) AND (char_length(type_code) <= 30)))` |
| 트리거 | `inquiries_set_updated_at` | `before update → set_updated_at()` |

#### `owner_verifications`

가게 관계자 확인 결과만. 서류 사진은 확인 즉시 지우고 저장하지 않음

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `place_id` | bigint | Y |  |  |
| `inquiry_id` | bigint | Y |  |  |
| `method` | text | Y |  | business_license(사업자등록증 대조) |
| `verified_by` | uuid | Y |  |  |
| `verified_on` | date | Y |  |  |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `owner_verifications_pkey` | `PRIMARY KEY (id)` |
| 외래 키 | `owner_verifications_inquiry_id_fkey` | `FOREIGN KEY (inquiry_id) REFERENCES inquiries(id)` |
| 외래 키 | `owner_verifications_place_id_fkey` | `FOREIGN KEY (place_id) REFERENCES places(id)` |
| 외래 키 | `owner_verifications_verified_by_fkey` | `FOREIGN KEY (verified_by) REFERENCES users(id)` |
| CHECK | `owner_verifications_method_check` | `CHECK (((char_length(method) >= 1) AND (char_length(method) <= 20)))` |
| 트리거 | `owner_verifications_set_updated_at` | `before update → set_updated_at()` |

#### `place_restrictions`

노출 제한(약한 것부터 단계). 유지가 원칙이고 조치는 공개한 기준대로만

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `place_id` | bigint | Y |  |  |
| `kind` | text | Y |  |  |
| `reason_code` | text | Y |  | 공통 코드 restriction_reason: business_load, review_attack, closure, privacy, safety, legal, evidence_gone |
| `inquiry_id` | bigint |  |  |  |
| `starts_at` | timestamptz | Y |  |  |
| `ends_at` | timestamptz |  |  | 기간 숨김은 90일 이내. 기간 없는 hidden은 예외 사유만. 일찍 풀면 그 시각으로 당김 |
| `approved_by` | uuid | Y |  |  |
| `ended_by` | uuid |  |  | 일찍 푼 관리자 |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `place_restrictions_pkey` | `PRIMARY KEY (id)` |
| 외래 키 | `place_restrictions_approved_by_fkey` | `FOREIGN KEY (approved_by) REFERENCES users(id)` |
| 외래 키 | `place_restrictions_ended_by_fkey` | `FOREIGN KEY (ended_by) REFERENCES users(id)` |
| 외래 키 | `place_restrictions_inquiry_id_fkey` | `FOREIGN KEY (inquiry_id) REFERENCES inquiries(id)` |
| 외래 키 | `place_restrictions_place_id_fkey` | `FOREIGN KEY (place_id) REFERENCES places(id)` |
| CHECK | `place_restrictions_hidden_period_check` | `CHECK (((kind <> 'hidden') OR (ends_at IS NULL) OR (ends_at <= (starts_at + '90 days'::interval))))` |
| CHECK | `place_restrictions_hidden_reason_check` | `CHECK (((kind <> 'hidden') OR (ends_at IS NOT NULL) OR (reason_code = ANY (ARRAY['privacy', 'safety', 'legal', 'evidence_gone']))))` |
| CHECK | `place_restrictions_kind_check` | `CHECK ((kind = ANY (ARRAY['ranking_excluded', 'reviews_closed', 'hidden'])))` |
| CHECK | `place_restrictions_period_check` | `CHECK (((ends_at IS NULL) OR (ends_at > starts_at)))` |
| CHECK | `place_restrictions_reason_code_check` | `CHECK (((char_length(reason_code) >= 1) AND (char_length(reason_code) <= 30)))` |
| 인덱스 | `place_restrictions_place_id_ends_at_idx` | `btree (place_id, ends_at)` |
| 트리거 | `place_restrictions_set_updated_at` | `before update → set_updated_at()` |

#### `mail_outbox`

보낼 메일 목록(트랜잭션 아웃박스). 요청은 같은 트랜잭션에서 이 표에 쓰기만 하고, 예약 작업이 Amazon SES로 보내며 실패하면 늘어나는 간격으로 다시 시도. SES가 멈춰도 문의 접수는 실패하지 않음

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `template` | text | Y |  | 메일 종류(문의 회신, 운영자 요약 등) |
| `to_email` | text | Y |  | 받는 주소. 보낸 뒤 5일이 지나면 지움(purge_after, POL-PRIV-04) |
| `payload` | jsonb | Y |  | 본문을 채울 값. 개인정보는 필요한 것만 |
| `status` | text | Y | `'queued'` |  |
| `attempts` | smallint | Y | `0` |  |
| `next_attempt_at` | timestamptz | Y |  |  |
| `sent_at` | timestamptz |  |  |  |
| `last_error` | text |  |  |  |
| `purge_after` | timestamptz |  |  | 이 시각이 지나면 행을 지움(받는 주소 보관 최소화) |
| `template_id` | bigint |  |  | 보낼 때 쓴 메일 템플릿 판 |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `mail_outbox_pkey` | `PRIMARY KEY (id)` |
| 외래 키 | `mail_outbox_template_id_fkey` | `FOREIGN KEY (template_id) REFERENCES message_templates(id)` |
| CHECK | `mail_outbox_attempts_check` | `CHECK (((attempts >= 0) AND (attempts <= 10)))` |
| CHECK | `mail_outbox_last_error_check` | `CHECK ((char_length(last_error) <= 500))` |
| CHECK | `mail_outbox_status_check` | `CHECK ((status = ANY (ARRAY['queued', 'sent', 'failed'])))` |
| CHECK | `mail_outbox_template_check` | `CHECK (((char_length(template) >= 1) AND (char_length(template) <= 40)))` |
| CHECK | `mail_outbox_to_email_check` | `CHECK (((char_length(to_email) >= 3) AND (char_length(to_email) <= 254)))` |
| 인덱스 | `mail_outbox_status_next_attempt_at_idx` | `btree (status, next_attempt_at)` |
| 트리거 | `mail_outbox_set_updated_at` | `before update → set_updated_at()` |

#### `sync_runs`

정기 작업 실행 기록. 실패하면 오류 로그로 알림

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `job` | text | Y |  | 인허가 동기화, 도로명주소, 지도 파일 생성, 매일 백업, 근거 링크 점검 |
| `started_at` | timestamptz | Y |  |  |
| `finished_at` | timestamptz |  |  |  |
| `inserted_count` | integer |  |  |  |
| `updated_count` | integer |  |  |  |
| `closed_count` | integer |  |  |  |
| `status` | text | Y |  |  |
| `error` | text |  |  |  |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |
| `updated_at` | timestamptz | Y | `now()` | 고친 시각(트리거가 채움) |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `sync_runs_pkey` | `PRIMARY KEY (id)` |
| CHECK | `sync_runs_error_check` | `CHECK ((char_length(error) <= 1000))` |
| CHECK | `sync_runs_job_check` | `CHECK ((job = ANY (ARRAY['license', 'juso', 'map_tiles', 'backup', 'link_check'])))` |
| CHECK | `sync_runs_status_check` | `CHECK ((status = ANY (ARRAY['running', 'ok', 'failed'])))` |
| 트리거 | `sync_runs_set_updated_at` | `before update → set_updated_at()` |

#### `event_logs`

행동 로그. Phase 1은 파티션 없는 표, 행이 1천만 건을 넘거나 삭제가 느려지면 occurred_at 월별 파티션으로 바꿈(기본 키에 occurred_at을 미리 넣어 둠). 원본 14개월 보관 뒤 삭제, 지우기 전 event_monthly_stats에 월별 집계(2026-12-10 사용자 결정). 화면이 모아 보낸 묶음을 API가 그 요청 안에서 한 번에 넣는다(서버 메모리에 모았다가 나중에 넣지 않음). 쌓기만 하는 표라 외래 키 없이 번호만 둔다

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | bigint | Y | `identity(always)` | 내부 번호(밖으로 내보내지 않음) |
| `occurred_at` | timestamptz | Y |  |  |
| `event_type` | text | Y |  |  |
| `anon_id` | uuid |  |  | 브라우저·앱 익명 ID |
| `user_id` | uuid |  |  | 탈퇴 시 비움 |
| `device` | text |  |  |  |
| `place_id` | bigint |  |  |  |
| `list_id` | bigint |  |  |  |
| `entry` | text |  |  | 들어온 길 |
| `props` | jsonb |  |  | 정해진 보충 값만(길찾기 앱 종류 등). 위치는 넣지 않음 |
| `created_at` | timestamptz | Y | `now()` | 만든 시각 |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `event_logs_pkey` | `PRIMARY KEY (id, occurred_at)` |
| CHECK | `event_logs_device_check` | `CHECK ((char_length(device) <= 10))` |
| CHECK | `event_logs_entry_check` | `CHECK ((entry = ANY (ARRAY['search', 'video_link', 'map', 'share', 'direct'])))` |
| CHECK | `event_logs_event_type_check` | `CHECK (((char_length(event_type) >= 1) AND (char_length(event_type) <= 40)))` |
| 인덱스 | `event_logs_event_type_occurred_at_idx` | `btree (event_type, occurred_at)` |

## 부록 B. 로그인 공식 표(`auth` 스키마)

Spring Session JDBC 4.2.0과 Spring Security WebAuthn 7.2.0의 공식 PostgreSQL 스키마를 그대로 옮긴 표다([0010](../decisions/0010-phase1-schema-migration.md)). 공식 스키마라서 `varchar`·시간대 없는 `timestamp`가 있고, 이 표들만 규약의 예외다. 라이브러리를 올릴 때 공식 스키마가 바뀌었는지 확인하고, 바뀌었으면 새 마이그레이션으로 따라간다. 세션 표는 짧게 살고 로그인 정보를 담으므로 별도 백업(`pg_dump`)에서 스키마째 뺀다.

#### `spring_session`

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `primary_id` | character(36) | Y |  |  |
| `session_id` | character(36) | Y |  |  |
| `creation_time` | bigint | Y |  |  |
| `last_access_time` | bigint | Y |  |  |
| `max_inactive_interval` | integer | Y |  |  |
| `expiry_time` | bigint | Y |  |  |
| `principal_name` | varchar(100) |  |  |  |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `spring_session_pk` | `PRIMARY KEY (primary_id)` |
| 고유 인덱스 | `spring_session_ix1` | `btree (session_id)` |
| 인덱스 | `spring_session_ix2` | `btree (expiry_time)` |
| 인덱스 | `spring_session_ix3` | `btree (principal_name)` |

#### `spring_session_attributes`

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `session_primary_id` | character(36) | Y |  |  |
| `attribute_name` | varchar(200) | Y |  |  |
| `attribute_bytes` | bytea | Y |  |  |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `spring_session_attributes_pk` | `PRIMARY KEY (session_primary_id, attribute_name)` |
| 외래 키 | `spring_session_attributes_fk` | `FOREIGN KEY (session_primary_id) REFERENCES auth.spring_session(primary_id) ON DELETE CASCADE` |

#### `user_entities`

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `id` | varchar(1000) | Y |  | 내부 번호(밖으로 내보내지 않음) |
| `name` | varchar(100) | Y |  |  |
| `display_name` | varchar(200) |  |  |  |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `user_entities_pkey` | `PRIMARY KEY (id)` |
| 고유 | `user_entities_name_key` | `UNIQUE (name)`. 공식 스키마에 더한 제약. `name`은 운영자 회원 번호이고 한 사람에 패스키 사용자 하나(`V202612101600`, [0020](../decisions/0020-passkey-second-factor.md)) |

#### `user_credentials`

| 열 | 타입 | 필수 | 기본값·생성 | 설명 |
| --- | --- | --- | --- | --- |
| `credential_id` | varchar(1000) | Y |  |  |
| `user_entity_user_id` | varchar(1000) | Y |  |  |
| `public_key` | bytea | Y |  |  |
| `signature_count` | bigint |  |  |  |
| `uv_initialized` | boolean |  |  |  |
| `backup_eligible` | boolean | Y |  |  |
| `authenticator_transports` | varchar(1000) |  |  |  |
| `public_key_credential_type` | varchar(100) |  |  |  |
| `backup_state` | boolean | Y |  |  |
| `attestation_object` | bytea |  |  |  |
| `attestation_client_data_json` | bytea |  |  |  |
| `created` | timestamp |  |  |  |
| `last_used` | timestamp |  |  |  |
| `label` | varchar(1000) | Y |  |  |

| 종류 | 이름 | 정의 |
| --- | --- | --- |
| 기본 키 | `user_credentials_pkey` | `PRIMARY KEY (credential_id)` |

