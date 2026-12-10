# DB 복구

| 항목 | 내용 |
| --- | --- |
| 상태 | [계획 M6] |
| 언제 쓰나 | 데이터를 잘못 지우거나 고쳤을 때, DB 인스턴스가 망가졌을 때 |
| 알아차리는 신호 | 운영자 제보, 5xx 급증, DB 지표 이상, 백업 실패 알림 |
| 영향 | 전체 장애(S1). 복구 중 쓰기 중단 가능 |
| 필요한 권한 | Cloud SQL 관리자 역할이 있는 소유자 계정, 마이그레이션 역할 |
| 예상 시간 | 목표 4시간 이내(RTO), 데이터 손실 몇 분 이내(RPO) |
| 더 올릴 곳(에스컬레이션) | Google Cloud 지원(결제 계정의 지원 요금제에 따름) |

어떤 방법을 쓸지는 [운영 매뉴얼 7.2절](../ops/operations-manual.md#72-어떤-방법으로-되살릴까)의 표로 고른다. 공통으로 먼저 할 일:

1. 쓰기로 데이터가 더 망가지고 있으면 [점검 모드](maintenance-mode.md)를 켠다.
2. 사고 시각을 최대한 정확히 찾는다(관리자 조치는 `admin_audit_logs`, 배포는 리비전 생성 시각, 개발자 쿼리는 pgAudit 로그). 시점 복구는 이 시각 **직전**으로 한다.
3. 지금 상태를 보존한다: `gcloud sql backups create --async --instance=matfollow-db`. 복구가 잘못돼도 여기로 돌아온다.
4. 장애 Issue를 열고 진행을 적는다.

## 1. 일부 데이터를 되살리기(시점 복구)

최근 7일 안에 특정 표·행을 잘못 지우거나 고친 경우. 운영 DB는 그대로 두고, 과거 시점의 사본에서 필요한 행만 가져온다.

```bash
# 사고 직전 시각(UTC, RFC 3339)으로 새 인스턴스를 만든다. 기존 인스턴스에 덮어쓸 수는 없다.
gcloud sql instances clone matfollow-db matfollow-db-pitr-<YYYYMMDD> \
  --point-in-time='<2026-12-10T05:30:00Z>'
```

- 한국 시각에서 9시간을 빼 UTC로 적는다.
- 새 인스턴스가 사설 IP로 뜨는지, IAM DB 사용자가 함께 있는지 확인한다([확인 필요]: M6 복구 시험에서 복제본에 무엇이 따라오는지 기록).
- 사본에서 필요한 행만 뽑는다. 예: `pg_dump --data-only --table=app.<표> ...` 또는 조건을 건 `\copy (select ...) to ...`.
- 운영 DB에 넣기 전에 외래 키·고유 제약과 부딪치지 않는지 미리보기 DB에서 먼저 넣어 본다.
- 운영에 넣는 작업은 마이그레이션 역할로 하고, 무엇을 몇 행 넣었는지 Issue에 남긴다. 운영자 화면에서 고칠 수 있는 양이면 관리자 화면으로 고친다(감사 기록이 남는다).
- 끝나면 사본 인스턴스를 지운다(비용): `gcloud sql instances delete matfollow-db-pitr-<YYYYMMDD>`. 삭제 방지가 켜져 있으면 먼저 끈다.

## 2. 인스턴스 전체를 되살리기

인스턴스가 망가졌거나 데이터 전체가 잘못된 경우. 두 가지 중 고른다.

**가. 시점 복구 새 인스턴스로 전환(권장, 손실 최소)**

1. 1절의 `clone` 명령으로 사고 직전 시각의 새 인스턴스를 만든다.
2. 운영 설정(플래그, 백업, PITR, 유지보수 창, 삭제 방지, IAM 사용자)이 같은지 확인하고 다르면 맞춘다.
3. Cloud Run 서비스와 Job의 `SPRING_DATASOURCE_URL`에서 `cloudSqlInstance`를 새 인스턴스로 바꿔 배포한다.
4. 화면과 쓰기를 확인한 뒤 점검 모드를 끈다.
5. 옛 인스턴스는 원인 분석이 끝날 때까지 남겨 두었다가 지운다. 인스턴스 이름이 바뀌었으면 [배포 가이드](../ops/deployment-guide.md)와 `infra/` 설정을 고친다.

**나. 자동 백업을 같은 인스턴스에 복원(이름 유지, 백업 이후 데이터는 잃음)**

```bash
gcloud sql backups list --instance=matfollow-db
gcloud sql backups restore <BACKUP_ID> --restore-instance=matfollow-db
```

- 복원하면 그 인스턴스의 지금 데이터는 모두 백업 시점으로 덮어써진다. 공통 3단계의 수동 백업이 있는지 꼭 확인한다.
- 백업 시점(하루 한 번) 이후의 데이터는 사라진다. 그래서 가를 먼저 고려한다.

## 3. 덤프 파일로 되살리기

7일보다 오래된 시점이 필요하거나, 인스턴스·백업까지 함께 잃은 경우.

1. `<PROJECT_ID>-db-dumps` 버킷에서 원하는 날짜의 파일을 고른다(일별 30일, 월별 12개월).
2. 새 Cloud SQL 인스턴스(PostgreSQL 18, 같은 플래그)와 빈 `matfollow` DB를 만들고, 역할(마이그레이션·실행 역할)을 먼저 준비한다. 확장(`postgis`, `pg_trgm`)은 덤프에 들어 있으므로 따로 만들지 않는다(`cloudsqlsuperuser` 역할이 있는 사용자로 복원해야 확장을 만들 수 있다).
3. 같은 메이저 버전의 `pg_restore`로 복원한다(`pg_restore -d matfollow <파일>`). 덤프에는 `app`·`auth` 스키마, 확장, 권한이 모두 들어 있어 손으로 다시 만들 표가 없다. 운영자 패스키(`auth.user_entities`, `auth.user_credentials`)도 그대로 돌아온다. 로그인 세션 표는 구조만 있고 데이터가 없으므로 복원 뒤 모든 사용자는 다시 로그인한다(패스키를 다시 등록할 필요는 없다). 백업 범위는 `infra/backup/pg-dump-filter.txt`이고 `BackupDumpTests`가 이 순서로 백업·복원을 확인한다([0018](../decisions/0018-backup-scope-includes-passkeys.md)).
4. Flyway 기록 표(`app.flyway_schema_history`)가 덤프에 함께 있는지 확인하고, 이후 마이그레이션을 `migrate` Job으로 적용한다.
5. 2절 가의 3~5단계로 전환한다.

## 4. 끝난 뒤

- 무엇을 언제 시점으로 되살렸고, 잃은 데이터가 있는지 Issue와 사후 기록에 남긴다.
- 개인정보가 담긴 사본·덤프 파일을 작업 PC에 받았으면 지운다.
- 사용자에게 보이는 데이터가 사라졌다면(문의 등) 영향받은 사람에게 알릴지 판단한다.
