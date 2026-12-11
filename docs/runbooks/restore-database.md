# DB 복구

| 항목 | 내용 |
| --- | --- |
| 상태 | [계획 M6] |
| 언제 쓰나 | 데이터를 잘못 지우거나 고쳤을 때, 서버나 디스크가 망가졌을 때 |
| 알아차리는 신호 | 운영자 제보, 5xx 급증, 서버 상태 검사 실패, 백업 실패 알림 |
| 영향 | 전체 장애(S1). 복구 중 쓰기 중단 가능 |
| 필요한 권한 | EC2·EBS 관리 권한과 Session Manager 접속이 있는 소유자 계정, 마이그레이션 역할 |
| 예상 시간 | 목표 4시간 이내(RTO), 데이터 손실 24시간 이내(RPO) |
| 더 올릴 곳(에스컬레이션) | AWS Support(계정의 지원 플랜에 따름) |

오픈 전에는 DB가 EC2 서버 안의 컨테이너다([0027](../decisions/0027-single-ec2-before-launch.md)). 백업은 매일 `pg_dump` 파일(S3)과 매일 EBS 스냅숏(7개) 두 가지이고, 시점 복구는 없다. 어떤 방법을 쓸지는 [운영 매뉴얼 7.2절](../ops/operations-manual.md#72-어떤-방법으로-되살릴까)의 표로 고른다. 공통으로 먼저 할 일:

1. 쓰기로 데이터가 더 망가지고 있으면 [점검 모드](maintenance-mode.md)를 켠다.
2. 사고 시각을 최대한 정확히 찾는다(관리자 조치는 `admin_audit_logs`, 배포는 `/opt/matfollow/deployments.log`, 개발자 접속은 Session Manager 세션 기록).
3. 지금 상태를 보존한다: 서버 디스크의 수동 스냅숏 `aws ec2 create-snapshot --volume-id <볼륨 ID> --description "before-restore-<YYYYMMDD>"`. 복구가 잘못돼도 여기로 돌아온다.
4. 장애 Issue를 열고 진행을 적는다.

## 1. 일부 데이터를 되살리기

특정 표·행을 잘못 지우거나 고친 경우. 운영 DB는 그대로 두고, 사고 전 덤프에서 필요한 행만 가져온다.

1. `matfollow-db-dumps` 버킷에서 사고 직전 날짜의 파일을 고른다(일별 30일, 월별 12개월). 그 뒤에 입력한 데이터는 덤프에 없다.
2. Session Manager로 서버에 들어가 파일을 받고, 같은 서버에 임시 DB를 만들어 복원한다.

```bash
aws s3 cp s3://matfollow-db-dumps/<파일> /tmp/restore.dump
docker compose exec -T db createdb -U matfollow_owner matfollow_restore
docker compose exec -T db pg_restore -U matfollow_owner -d matfollow_restore < /tmp/restore.dump
```

3. 임시 DB에서 필요한 행만 뽑는다. 예: 조건을 건 `\copy (select ...) to ...`.
4. 운영 DB에 넣기 전에 외래 키·고유 제약과 부딪치지 않는지 로컬 Compose DB에서 먼저 넣어 본다.
5. 운영에 넣는 작업은 마이그레이션 역할로 하고, 무엇을 몇 행 넣었는지 Issue에 남긴다. 관리자 화면에서 고칠 수 있는 양이면 관리자 화면으로 고친다(감사 기록이 남는다).
6. 끝나면 임시 DB와 파일을 지운다: `docker compose exec -T db dropdb -U matfollow_owner matfollow_restore`, `rm /tmp/restore.dump`.

## 2. 서버나 디스크 전체를 되살리기

서버가 망가졌거나 디스크 전체가 잘못된 경우. 자동 복구로 서버만 다시 켜진 경우(디스크는 그대로)는 `docker compose ps`로 컨테이너가 다시 떴는지만 본다.

1. 사고 직전의 EBS 스냅숏(Data Lifecycle Manager가 만든 것)으로 새 볼륨을 만든다. 같은 가용 영역에 만든다.
2. 서버를 멈추고 기존 루트 볼륨을 떼어 낸 뒤 새 볼륨을 같은 장치 이름으로 붙이고 켠다. 서버 자체를 잃었으면 Terraform으로 서버를 새로 만들고, 사용자 데이터 대신 스냅숏에서 만든 볼륨을 붙인다([확인 필요]: M6 복구 시험에서 Terraform 절차를 확정해 여기에 적는다).
3. 탄력적 IP가 새 서버에 붙었는지, `docker compose ps`로 모든 컨테이너가 건강한지 본다.
4. 화면과 쓰기를 확인한 뒤 점검 모드를 끈다.
5. 옛 볼륨은 원인 분석이 끝날 때까지 남겨 두었다가 지운다.

## 3. 덤프 파일로 되살리기

스냅숏 7개보다 오래된 시점이 필요하거나, 서버와 스냅숏을 함께 잃은 경우.

1. `matfollow-db-dumps` 버킷에서 원하는 날짜의 파일을 고른다.
2. 서버의 `db` 컨테이너를 빈 볼륨으로 새로 띄우고 역할(마이그레이션·실행 역할)을 먼저 준비한다(첫 구축과 같은 역할 스크립트). 확장(`postgis`, `pg_trgm`)은 덤프에 들어 있으므로 따로 만들지 않는다.
3. 같은 메이저 버전의 `pg_restore`로 복원한다(`pg_restore -d matfollow <파일>`). 덤프에는 `app`·`auth` 스키마, 확장, 권한이 모두 들어 있어 손으로 다시 만들 표가 없다. 운영자 패스키(`auth.user_entities`, `auth.user_credentials`)도 그대로 돌아온다. 로그인 세션 표는 구조만 있고 데이터가 없으므로 복원 뒤 모든 사용자는 다시 로그인한다(패스키를 다시 등록할 필요는 없다). 백업 범위는 `infra/backup/pg-dump-filter.txt`이고 `BackupDumpTests`가 이 순서로 백업·복원을 확인한다([0018](../decisions/0018-backup-scope-includes-passkeys.md)).
4. Flyway 기록 표(`app.flyway_schema_history`)가 덤프에 함께 있는지 확인하고, 이후 마이그레이션을 배포 스크립트의 마이그레이션 단계로 적용한다.
5. 2절의 3~5단계로 확인한다.

## 4. 끝난 뒤

- 무엇을 언제 시점으로 되살렸고, 잃은 데이터가 있는지 Issue와 사후 기록에 남긴다.
- 개인정보가 담긴 덤프 파일을 서버나 작업 PC에 받았으면 지운다.
- 사용자에게 보이는 데이터가 사라졌다면(문의 등) 영향받은 사람에게 알릴지 판단한다.
- 공통 3단계에서 만든 수동 스냅숏은 문제가 없으면 지운다(저장 요금).
