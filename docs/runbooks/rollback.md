# 되돌리기

| 항목 | 내용 |
| --- | --- |
| 상태 | [계획 M6] |
| 언제 쓰나 | 배포 직후 오류율·지연이 늘었거나 기능이 깨졌을 때. 원인을 찾기 전에 먼저 되돌린다 |
| 알아차리는 신호 | 알림 "5xx 급증"·"지연"·"가용성 검사 실패"가 배포 직후에 옴 |
| 영향 | 굽는 시간 안에는 영향 없음(트래픽 전환만). 그 뒤에는 새 작업이 뜨는 몇 분 동안 옛 작업이 계속 받다가 바뀜 |
| 필요한 권한 | ECS 서비스 갱신 권한이 있는 소유자 계정 |
| 예상 시간 | 5~10분(확인 포함 20분) |
| 더 올릴 곳(에스컬레이션) | 되돌려도 낫지 않으면 배포 문제가 아니다. 운영 매뉴얼 4.3절로 원인 찾기 |

웹(Nuxt)과 API(Spring)는 ECS 작업 정의 한 개정에 함께 들어 있어 함께 되돌아간다([0025](../decisions/0025-hosting-on-aws.md)). 배포는 블루/그린이라, 배포 뒤 굽는 시간(10분) 동안은 옛 개정(블루)이 떠 있다.

## 1. 굽는 시간 안(배포 뒤 10분 이내)

블루가 아직 떠 있으므로 트래픽만 되돌린다. 새 작업을 띄우지 않아 바로 끝난다.

- 배포에 CloudWatch 알림(5xx·지연)을 걸어 두었으면 ECS가 스스로 블루로 되돌린다. 서비스의 배포 기록에서 `ROLLBACK`이 됐는지 본다.
- 손으로 할 때는 콘솔의 ECS → 클러스터 `matfollow` → 서비스 `matfollow` → 배포 탭에서 진행 중인 배포를 멈추고 되돌린다.
- [확인 필요] CLI 명령과 알림 연결 방식은 M6 첫 배포에서 실제로 해 보고 여기에 적는다([블루/그린 배포](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/deployment-type-blue-green.html)).

## 2. 굽는 시간 뒤

### 2.1 되돌릴 개정 찾기

```bash
aws ecs describe-services --cluster matfollow --services matfollow \
  --query 'services[0].taskDefinition'
aws ecs list-task-definitions --family-prefix matfollow-web-api --sort DESC --max-items 5
```

- 첫 명령이 지금 개정이다. 목록에서 문제가 없던 마지막 개정을 고른다.
- GitHub Actions 배포 기록(작업 요약)의 개정 번호와 커밋 SHA로 어느 PR인지 확인한다.

### 2.2 이전 개정으로 다시 배포

```bash
aws ecs update-service --cluster matfollow --service matfollow \
  --task-definition matfollow-web-api:<이전 개정>
```

새로 빌드하지 않고 이전 이미지로 작업을 새로 띄운다. 이것도 블루/그린으로 진행되므로 새 작업이 건강해야 트래픽이 옮겨 간다.

## 3. 확인

- 가용성 검사가 다시 통과하는지, 5xx 비율과 p95가 평소로 돌아왔는지 본다(5~10분). API 검사 대상(`/api/v1/site-settings`)은 CDN이 최대 5분 캐시하므로, 바로 확인하려면 ALB 대상 응답 지표를 본다.
- 화면 첫 페이지와 가게 상세를 직접 열어 본다.

## 4. DB 마이그레이션이 함께 배포된 경우

마이그레이션은 앞으로 호환되는 추가형만 하므로([배포 가이드 7.2절](../ops/deployment-guide.md#72-db-마이그레이션-규칙-구축됨-규칙--계획-m6-작업)), 이전 개정은 새 스키마에서도 돈다. 되돌린 뒤 DB는 그대로 둔다.

- 마이그레이션 자체가 문제(데이터를 잘못 바꿈)였다면 새 마이그레이션으로 고치거나 [DB 복구](restore-database.md)를 쓴다. Flyway 기록을 손으로 고치지 않는다.
- 규칙을 어긴 마이그레이션(열 삭제·이름 변경)이 들어가 이전 개정이 돌지 않으면, 되돌리지 말고 고친 코드를 빨리 배포하거나 [점검 모드](maintenance-mode.md)로 쓰기를 막는다.

## 5. 이후

- 다음 `main` 배포는 다시 최신 코드를 배포한다. 고치는 PR을 합치기 전까지는 문제 PR을 `git revert`한 PR을 먼저 합쳐 `main`과 운영을 맞춘다(스쿼시 합치기라 PR 하나가 커밋 하나다, [0009](../decisions/0009-squash-merge-and-english-commits.md)).
- 장애였다면 [운영 매뉴얼 6장](../ops/operations-manual.md#6-장애-대응)대로 Issue와 사후 기록을 남긴다.
- 인프라 설정(CloudFront, ALB, 서비스 설정)을 바꾼 Terraform PR이 원인이면 그 PR을 되돌리는 PR을 합친다. 콘솔에서 손으로 고치지 않는다.
