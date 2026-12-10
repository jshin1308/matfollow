# 정기 작업 다시 돌리기

| 항목 | 내용 |
| --- | --- |
| 상태 | [계획 M6] |
| 언제 쓰나 | Cloud Run Job 실패 알림이 왔을 때 |
| 알아차리는 신호 | 알림 "정기 작업 실패"(운영 매뉴얼 4.2절) |
| 영향 | 작업에 따라 다름: 메일 지연, 백업 누락, 폐업 반영 지연 |
| 필요한 권한 | `deployer` 또는 Job 실행 권한이 있는 소유자 계정 |
| 예상 시간 | 15~30분 |
| 더 올릴 곳(에스컬레이션) | 이틀 넘게 실패하거나 사용자 영향이 있으면 부분 장애로 Issue |

목표는 실패한 날 안에 다시 성공시키는 것이다([운영 매뉴얼 3.1절](../ops/operations-manual.md#31-기술-목표slo-계획-m6)). 작업 목록은 [배포 가이드 4.5절](../ops/deployment-guide.md#45-cloud-run-job과-cloud-scheduler)에 있다.

## 1. 실패 원인 보기

```bash
gcloud run jobs executions list --job=<작업 이름> --region=asia-northeast3 --limit=5
```

로그 탐색기에서 `resource.type="cloud_run_job"`, `resource.labels.job_name="<작업 이름>"`으로 오류를 본다. 인허가 동기화처럼 `sync_runs`에 결과를 남기는 작업은 그 행의 오류 내용도 본다.

| 흔한 원인 | 조치 |
| --- | --- |
| 외부 서비스 일시 장애·시간 초과(공공데이터포털, Mailgun) | 상대 상태를 확인하고 잠시 뒤 다시 돌린다 |
| DB 연결 실패 | Cloud SQL 상태, 연결 수(운영 매뉴얼 4.4절), Direct VPC egress 서브넷 IP 부족 확인 |
| 메모리 부족·시간 초과 | 작업 설정(메모리, `--task-timeout`)을 늘리는 PR |
| 코드 오류 | 고치는 PR → 배포 뒤 다시 돌린다 |

## 2. 다시 돌리기

```bash
gcloud run jobs execute <작업 이름> --region=asia-northeast3 --wait
```

- 작업은 여러 번 돌려도 결과가 같게(멱등) 만든다. 인허가 동기화는 바뀐 행만 갱신하고, `mail-dispatch`는 보내지 않은 행만 보내며, `db-dump`는 날짜별 파일 이름을 쓴다. 그래서 다시 돌려도 중복이 생기지 않는다.
- 같은 작업이 동시에 두 번 돌지 않게, Scheduler가 다음에 실행하기 전에 끝나는지 확인한다.

## 3. 확인과 기록

- 실행이 성공으로 끝났는지, `sync_runs`나 버킷에 결과가 생겼는지 본다.
- 같은 작업이 이틀 넘게 실패했거나, 실패로 사용자에게 영향이 있었으면(메일 미발송 등) 부분 장애로 보고 Issue를 연다.
- `mail-dispatch` 실패로 권리자 요청 알림이 늦었으면 두 운영자에게 직접 알린다.
