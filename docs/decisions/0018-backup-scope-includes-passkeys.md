---
status: accepted
date: 2026-12-10
---

# 매일 별도 백업은 운영자 패스키와 확장을 담고, 로그인 세션 데이터만 뺀다

## 맥락과 문제

매일 `pg_dump` 별도 백업(`db-dump` Job, 3-2-1 백업의 다른 한 벌)은 `app` 스키마만 담기로 되어 있었다(배포 가이드 4.5절). 로그인 세션을 빼려고 `auth` 스키마를 통째로 뺐는데, 같은 스키마에 Spring Security WebAuthn의 운영자 패스키 표(`user_entities`, `user_credentials`)도 있다. 그래서 이 백업으로 복구하면 모든 운영자가 패스키를 다시 등록해야 했다. 패스키 분실 복구 절차(POL-AUTH-06)는 다른 소유자의 확인이 필요하므로, 소유자 전원이 한꺼번에 패스키를 잃으면 관리자 화면에 들어갈 방법이 없다.

시험으로 확인하다가 문제를 하나 더 찾았다. 확장(`postgis`, `pg_trgm`)이 `public`이 아니라 `app` 스키마에 있다. 기반 마이그레이션 주석은 "확장은 public에 둔다"고 했지만, Flyway가 마이그레이션하는 동안 검색 경로를 `app`으로 두어서 그곳에 만들어졌다. `pg_dump -n app`처럼 스키마만 고르면 확장은 덤프에 들어가지 않는다. 그러면 복원할 때 `app.gin_trgm_ops`를 찾지 못해 인덱스 복원이 실패한다.

## 결정

백업 범위를 저장소의 목록 파일 하나 `infra/backup/pg-dump-filter.txt`에 적는다. `db-dump` Job(M6)은 `pg_dump --format=custom --filter=<그 파일>`로 뜬다. `--filter`는 PostgreSQL 17부터 있는 공식 옵션이고, 운영 DB는 18이다([pg_dump 문서](https://www.postgresql.org/docs/18/app-pgdump.html)).

| 줄 | 이유 |
| --- | --- |
| `include schema app` | 앱 표 전체와 Flyway 기록 표 |
| `include extension postgis`, `include extension pg_trgm` | 확장이 `app`에 있어 스키마만 고르면 빠진다. 덤프에 넣어야 빈 DB에 그대로 복원된다 |
| `include schema auth` | 운영자 패스키가 복원 뒤에도 있어야 한다 |
| `exclude table_data auth.spring_session`, `exclude table_data auth.spring_session_attributes` | 세션은 곧 만료되는 데이터이고 로그인 정보를 담는다. 공식 `--exclude-table-data` 방식이라 표 구조는 남고 데이터만 빠진다 |

- 이제 복원은 빈 DB에 `pg_restore` 한 번으로 끝난다. 손으로 다시 만들 표나 권한이 없다(DB 복구 runbook 3절).
- 확장을 `public`으로 옮기지 않는다. PostGIS는 2.3부터 `ALTER EXTENSION ... SET SCHEMA`로 옮길 수 없는 확장이다. 옮기려면 지우고 다시 만들어야 해서 공간 열과 인덱스를 모두 다시 만들어야 하는데, 지금 위치가 동작에 문제를 일으키지 않는다. 기반 마이그레이션의 주석은 적용한 파일이라 고치지 않고, 설계서 2장과 이 기록이 실제 위치를 적는다.
- Cloud SQL에서 확장을 만들려면 `cloudsqlsuperuser` 역할이 있어야 하므로, 복원은 그 역할이 있는 사용자로 한다.

## 결과

- 좋은 점:
  - 별도 백업만 있어도 운영자가 바로 다시 로그인할 수 있다. 세션만 새로 만들면 되고 패스키는 그대로다.
  - 백업 범위가 코드로 남아 시험이 지킨다.
- 나쁜 점:
  - 백업 파일에 운영자 패스키의 공개 키와 사용자 핸들이 들어간다. 다만 패스키의 비밀 키는 운영자 기기에만 있고 서버에는 공개 키만 저장되므로(WebAuthn 설계), 백업이 새어도 로그인할 수는 없다. 백업 버킷은 지금처럼 소유자만 읽는다.

## 확인 방법

- `BackupDumpTests`: PostGIS 컨테이너에서 이 목록 파일로 `pg_dump`를 뜨고 빈 DB에 `pg_restore`로 복원한 뒤 다음을 확인한다.
  - 패스키·앱 데이터·Flyway 기록이 남는다.
  - 세션 데이터는 비어 있고 세션 표 구조는 있다.
- 이 시험은 예전 범위(`include schema app`만)로 돌리면 확장이 없어서 복원에 실패한다. 그 실패를 확인한 뒤 지금 범위로 고쳤다.
