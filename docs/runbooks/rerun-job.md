# 정기 작업 다시 돌리기

| 항목 | 내용 |
| --- | --- |
| 상태 | [계획 M6] |
| 언제 쓰나 | 정기 작업(ECS 일회성 작업) 실패 알림이 왔을 때 |
| 알아차리는 신호 | 알림 "정기 작업 실패"(운영 매뉴얼 4.2절) |
| 영향 | 작업에 따라 다름: 메일 지연, 백업 누락, 폐업 반영 지연 |
| 필요한 권한 | `ecs:RunTask`와 작업 역할 `iam:PassRole`이 있는 소유자 계정 |
| 예상 시간 | 15~30분 |
| 더 올릴 곳(에스컬레이션) | 이틀 넘게 실패하거나 사용자 영향이 있으면 부분 장애로 Issue |

목표는 실패한 날 안에 다시 성공시키는 것이다([운영 매뉴얼 3.1절](../ops/operations-manual.md#31-기술-목표slo-계획-m6)). 작업 목록은 [배포 가이드 4.5절](../ops/deployment-guide.md#45-ecs-일회성-작업과-eventbridge-scheduler)에 있다.

## 1. 실패 원인 보기

```bash
# 최근에 멈춘 작업과 종료 코드·멈춘 이유
aws ecs list-tasks --cluster matfollow --family <작업 이름> --desired-status STOPPED
aws ecs describe-tasks --cluster matfollow --tasks <작업 ARN> \
  --query 'tasks[0].{reason:stoppedReason,exit:containers[0].exitCode}'
```

CloudWatch Logs Insights에서 로그 그룹 `/matfollow/jobs`를 고르고 로그 스트림 이름으로 그 작업을 걸러 오류를 본다. 인허가 동기화처럼 `sync_runs`에 결과를 남기는 작업은 그 행의 오류 내용도 본다. 작업이 아예 시작되지 않았다면 EventBridge Scheduler의 실패 기록(데드레터 큐를 두었으면 그 메시지)을 본다.

| 흔한 원인 | 조치 |
| --- | --- |
| 외부 서비스 일시 장애·시간 초과(공공데이터포털, Mailgun) | 상대 상태를 확인하고 잠시 뒤 다시 돌린다 |
| DB 연결 실패 | RDS 상태, 연결 수(운영 매뉴얼 4.4절), 보안 그룹, 비밀번호 비밀이 바뀌었는지 확인 |
| 작업이 시작되지 않음(`CannotPullContainerError`, 자원 부족) | ECR 이미지 태그, 서브넷 공인 IP 설정, Fargate 용량 확인 뒤 다시 돌린다 |
| 메모리 부족(`OutOfMemoryError`, 종료 코드 137) | 작업 정의의 메모리를 늘리는 Terraform PR |
| 코드 오류 | 고치는 PR → 배포 뒤 다시 돌린다 |

## 2. 다시 돌리기

```bash
aws ecs run-task --cluster matfollow --task-definition <작업 이름> --launch-type FARGATE \
  --network-configuration "awsvpcConfiguration={subnets=[<공개 서브넷>],securityGroups=[<작업 SG>],assignPublicIp=ENABLED}"
aws ecs wait tasks-stopped --cluster matfollow --tasks <작업 ARN>
```

- 작업은 여러 번 돌려도 결과가 같게(멱등) 만든다. 인허가 동기화는 바뀐 행만 갱신하고, `mail-dispatch`는 보내지 않은 행만 보내며, `db-dump`는 날짜별 파일 이름을 쓴다. 그래서 다시 돌려도 중복이 생기지 않는다.
- 같은 작업이 동시에 두 번 돌지 않게, 스케줄러가 다음에 실행하기 전에 끝나는지 확인한다.

## 3. 확인과 기록

- 종료 코드가 0인지, `sync_runs`나 S3 버킷에 결과가 생겼는지 본다.
- 같은 작업이 이틀 넘게 실패했거나, 실패로 사용자에게 영향이 있었으면(메일 미발송 등) 부분 장애로 보고 Issue를 연다.
- `mail-dispatch` 실패로 권리자 요청 알림이 늦었으면 두 운영자에게 직접 알린다.
