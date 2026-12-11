# DB 복구

| 항목 | 내용 |
| --- | --- |
| 상태 | [계획 M6] |
| 언제 쓰나 | 데이터를 잘못 지우거나 고쳤을 때, DB 인스턴스가 망가졌을 때 |
| 알아차리는 신호 | 운영자 제보, 5xx 급증, DB 지표 이상, 백업 실패 알림 |
| 영향 | 전체 장애(S1). 복구 중 쓰기 중단 가능 |
| 필요한 권한 | RDS 관리 권한이 있는 소유자 계정, 마이그레이션 역할 |
| 예상 시간 | 목표 4시간 이내(RTO), 데이터 손실 몇 분 이내(RPO) |
| 더 올릴 곳(에스컬레이션) | AWS Support(계정의 지원 플랜에 따름) |

어떤 방법을 쓸지는 [운영 매뉴얼 7.2절](../ops/operations-manual.md#72-어떤-방법으로-되살릴까)의 표로 고른다. RDS의 시점 복구와 스냅숏 복원은 **항상 새 인스턴스**를 만든다([시점 복구](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/USER_PIT.html)). 공통으로 먼저 할 일:

1. 쓰기로 데이터가 더 망가지고 있으면 [점검 모드](maintenance-mode.md)를 켠다.
2. 사고 시각을 최대한 정확히 찾는다(관리자 조치는 `admin_audit_logs`, 배포는 작업 정의 개정 등록 시각, 개발자 쿼리는 pgAudit 로그). 시점 복구는 이 시각 **직전**으로 한다.
3. 지금 상태를 보존한다: `aws rds create-db-snapshot --db-instance-identifier matfollow-db --db-snapshot-identifier matfollow-db-before-restore-<YYYYMMDD>`. 복구가 잘못돼도 여기로 돌아온다.
4. 장애 Issue를 열고 진행을 적는다.

## 1. 일부 데이터를 되살리기(시점 복구)

최근 7일 안에 특정 표·행을 잘못 지우거나 고친 경우. 운영 DB는 그대로 두고, 과거 시점의 사본에서 필요한 행만 가져온다.

```bash
# 되살릴 수 있는 가장 늦은 시각
aws rds describe-db-instances --db-instance-identifier matfollow-db \
  --query 'DBInstances[0].LatestRestorableTime'

# 사고 직전 시각(UTC)으로 새 인스턴스를 만든다
aws rds restore-db-instance-to-point-in-time \
  --source-db-instance-identifier matfollow-db \
  --target-db-instance-identifier matfollow-db-pitr-<YYYYMMDD> \
  --restore-time <2026-12-10T05:30:00Z> \
  --db-subnet-group-name <DB 서브넷 그룹> --vpc-security-group-ids <DB SG> \
  --db-parameter-group-name <운영과 같은 파라미터 그룹> --no-publicly-accessible
```

- 한국 시각에서 9시간을 빼 UTC로 적는다.
- 서브넷 그룹·보안 그룹·파라미터 그룹은 새 인스턴스에 따라오지 않을 수 있으므로 명령에서 운영과 같게 준다. DB 역할과 비밀번호는 데이터와 함께 돌아온다([확인 필요]: M6 복구 시험에서 무엇이 따라오는지 기록).
- 사본에서 필요한 행만 뽑는다. 예: `pg_dump --data-only --table=app.<표> ...` 또는 조건을 건 `\copy (select ...) to ...`. 사본은 사설 서브넷에 있으므로 Session Manager 포트 포워딩으로 붙는다([배포 가이드 부록 B](../ops/deployment-guide.md#부록-b-문서화하면서-찾은-빈틈과-제안) B6).
- 운영 DB에 넣기 전에 외래 키·고유 제약과 부딪치지 않는지 미리보기 DB에서 먼저 넣어 본다.
- 운영에 넣는 작업은 마이그레이션 역할로 하고, 무엇을 몇 행 넣었는지 Issue에 남긴다. 운영자 화면에서 고칠 수 있는 양이면 관리자 화면으로 고친다(감사 기록이 남는다).
- 끝나면 사본 인스턴스를 지운다(비용): `aws rds delete-db-instance --db-instance-identifier matfollow-db-pitr-<YYYYMMDD> --skip-final-snapshot`. 삭제 방지가 켜져 있으면 먼저 끈다.

## 2. 인스턴스 전체를 되살리기

인스턴스가 망가졌거나 데이터 전체가 잘못된 경우. RDS는 같은 인스턴스에 덮어쓸 수 없으므로 새 인스턴스로 옮긴다.

1. 1절 명령으로 사고 직전 시각의 새 인스턴스를 만든다(자동 백업 시점이 낫다면 `restore-db-instance-from-db-snapshot`으로 스냅숏에서 만든다).
2. 운영 설정(파라미터 그룹, 자동 백업 보관, 유지보수 창, 삭제 방지, 로그 내보내기, 저장 암호화)이 같은지 확인하고 다르면 맞춘다.
3. 새 인스턴스를 Terraform으로 가져오고(`terraform import` 또는 식별자 변수 변경) 서비스와 작업의 `SPRING_DATASOURCE_URL`을 새 엔드포인트로 바꿔 배포한다. 급하면 옛 인스턴스 이름을 바꾸고 새 인스턴스를 원래 이름(`matfollow-db`)으로 바꿔 엔드포인트를 유지하는 방법도 있다([확인 필요]: 이름 바꾸기 중 DNS 반영 시간).
4. 화면과 쓰기를 확인한 뒤 점검 모드를 끈다.
5. 옛 인스턴스는 원인 분석이 끝날 때까지 남겨 두었다가 지운다. 이름이 바뀌었으면 [배포 가이드](../ops/deployment-guide.md)와 `infra/terraform/`을 고친다.

## 3. 덤프 파일로 되살리기

7일보다 오래된 시점이 필요하거나, 인스턴스·백업까지 함께 잃은 경우.

1. `matfollow-db-dumps` 버킷에서 원하는 날짜의 파일을 고른다(일별 30일, 월별 12개월).
2. 새 RDS 인스턴스(PostgreSQL 18, 같은 파라미터 그룹)와 빈 `matfollow` DB를 만들고, 역할(마이그레이션·실행 역할)을 먼저 준비한다. 확장(`postgis`, `pg_trgm`)은 덤프에 들어 있으므로 따로 만들지 않는다(`rds_superuser` 역할이 있는 사용자로 복원해야 확장을 만들 수 있다).
3. 같은 메이저 버전의 `pg_restore`로 복원한다(`pg_restore -d matfollow <파일>`). 덤프에는 `app`·`auth` 스키마, 확장, 권한이 모두 들어 있어 손으로 다시 만들 표가 없다. 운영자 패스키(`auth.user_entities`, `auth.user_credentials`)도 그대로 돌아온다. 로그인 세션 표는 구조만 있고 데이터가 없으므로 복원 뒤 모든 사용자는 다시 로그인한다(패스키를 다시 등록할 필요는 없다). 백업 범위는 `infra/backup/pg-dump-filter.txt`이고 `BackupDumpTests`가 이 순서로 백업·복원을 확인한다([0018](../decisions/0018-backup-scope-includes-passkeys.md)).
4. Flyway 기록 표(`app.flyway_schema_history`)가 덤프에 함께 있는지 확인하고, 이후 마이그레이션을 `migrate` 작업으로 적용한다.
5. 2절의 3~5단계로 전환한다.

## 4. 끝난 뒤

- 무엇을 언제 시점으로 되살렸고, 잃은 데이터가 있는지 Issue와 사후 기록에 남긴다.
- 개인정보가 담긴 사본·덤프 파일을 작업 PC에 받았으면 지운다.
- 사용자에게 보이는 데이터가 사라졌다면(문의 등) 영향받은 사람에게 알릴지 판단한다.
- 공통 3단계에서 만든 수동 스냅숏은 문제가 없으면 지운다(저장 요금).
