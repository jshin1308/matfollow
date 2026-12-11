# 정기 작업 다시 돌리기

| 항목 | 내용 |
| --- | --- |
| 상태 | [계획 M6] |
| 언제 쓰나 | 정기 작업(`db-dump` 타이머, API 안의 예약 작업) 실패 알림이 왔을 때 |
| 알아차리는 신호 | 알림 "정기 작업 실패"(운영 매뉴얼 4.2절) |
| 영향 | 작업에 따라 다름: 백업 누락, 메일 지연, 폐업 반영 지연 |
| 필요한 권한 | Session Manager로 서버에 들어갈 수 있는 소유자 계정 |
| 예상 시간 | 15~30분 |
| 더 올릴 곳(에스컬레이션) | 이틀 넘게 실패하거나 사용자 영향이 있으면 부분 장애로 Issue |

목표는 실패한 날 안에 다시 성공시키는 것이다([운영 매뉴얼 3.1절](../ops/operations-manual.md#31-기술-목표slo-계획-m6)). 작업 목록은 [배포 가이드 4.4절](../ops/deployment-guide.md#44-정기-작업-계획-m6)에 있다.

## 1. 실패 원인 보기

```bash
aws ssm start-session --target <인스턴스 ID>

# db-dump(서버의 systemd 타이머)
systemctl list-timers 'matfollow-*'
journalctl -u matfollow-db-dump --since yesterday
```

API 안의 예약 작업(메일 발송, 인허가 동기화)은 CloudWatch Logs Insights에서 로그 그룹 `/matfollow/api`를 고르고 작업 로거 이름으로 걸러 본다. 인허가 동기화처럼 `sync_runs`에 결과를 남기는 작업은 그 행의 오류 내용도 본다.

| 흔한 원인 | 조치 |
| --- | --- |
| 외부 서비스 일시 장애·시간 초과(공공데이터포털, SES) | 상대 상태를 확인하고 잠시 뒤 다시 돌린다 |
| S3에 올리기 실패 | 서버 역할 권한, 버킷 이름(`DB_DUMP_BUCKET`), 디스크 남은 공간(`df -h`) 확인 |
| DB 연결 실패 | `docker compose ps`로 `db` 상태, 연결 수(운영 매뉴얼 4.4절), 비밀번호가 바뀌었는지 확인 |
| 메모리 부족(`OutOfMemoryError`, 종료 코드 137) | 컨테이너 메모리 한도와 서버 메모리 지표를 보고, 한도를 고치는 PR. 계속 모자라면 0027의 키우는 조건을 본다 |
| 코드 오류 | 고치는 PR → 배포 뒤 다시 돌린다 |

## 2. 다시 돌리기

```bash
# db-dump
sudo systemctl start matfollow-db-dump
journalctl -u matfollow-db-dump -f
```

- API 안의 예약 작업은 다음 주기에 저절로 이어서 한다(보내지 않은 메일만 보내고, 바뀐 행만 갱신). 바로 돌려야 하면 그 작업을 위한 관리 명령을 만들 때 이 절에 적는다.
- 작업은 여러 번 돌려도 결과가 같게(멱등) 만든다. `db-dump`는 날짜별 파일 이름을 써서 다시 돌려도 덮어쓸 뿐이다.

## 3. 확인과 기록

- `db-dump`는 `matfollow-db-dumps` 버킷에 그날 파일이 생겼는지 본다. 동기화는 `sync_runs`에 성공 행이 생겼는지 본다.
- 같은 작업이 이틀 넘게 실패했거나, 실패로 사용자에게 영향이 있었으면(메일 미발송 등) 부분 장애로 보고 Issue를 연다.
- 메일 발송 실패로 권리자 요청 알림이 늦었으면 두 운영자에게 직접 알린다.
