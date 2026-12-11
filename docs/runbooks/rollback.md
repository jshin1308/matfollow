# 되돌리기

| 항목 | 내용 |
| --- | --- |
| 상태 | [계획 M6] |
| 언제 쓰나 | 배포 직후 오류율·지연이 늘었거나 기능이 깨졌을 때. 원인을 찾기 전에 먼저 되돌린다 |
| 알아차리는 신호 | 알림 "5xx 급증"·"가용성 검사 실패"가 배포 직후에 옴, 배포 워크플로의 연기 시험 실패 |
| 영향 | 컨테이너를 바꾸는 30초가량 응답이 끊길 수 있다 |
| 필요한 권한 | GitHub Actions 워크플로 실행 권한, 또는 Session Manager로 서버에 들어갈 수 있는 소유자 계정 |
| 예상 시간 | 5분(확인 포함 15분) |
| 더 올릴 곳(에스컬레이션) | 되돌려도 낫지 않으면 배포 문제가 아니다. 운영 매뉴얼 4.3절로 원인 찾기 |

웹(Nuxt)과 API(Spring)는 같은 커밋 SHA의 이미지로 함께 되돌아간다. 이전 이미지가 ECR에 남아 있어 새로 빌드하지 않는다([0027](../decisions/0027-single-ec2-before-launch.md)). 배포 스크립트는 연기 시험이 실패하면 스스로 직전 SHA로 돌아간다([배포 가이드 7.1절](../ops/deployment-guide.md#71-배포-흐름-계획-m6)). 아래는 연기 시험을 통과했지만 문제가 뒤늦게 보인 경우다.

## 1. 되돌릴 SHA 찾기

- GitHub Actions의 배포 기록(작업 요약)에서 문제없던 마지막 배포의 커밋 SHA를 고른다.
- 서버에서도 볼 수 있다: Session Manager로 들어가 `tail -5 /opt/matfollow/deployments.log`.

## 2. 이전 SHA로 다시 배포

권장: GitHub Actions에서 `deploy.yml`을 손으로 실행(`Run workflow`)하고 입력에 되돌릴 SHA를 넣는다. 마이그레이션은 이미 적용된 것이라 건너뛴다.

급할 때(GitHub가 안 될 때 등):

```bash
aws ssm start-session --target <인스턴스 ID>
sudo /opt/matfollow/deploy.sh <이전 SHA>
```

## 3. 확인

- 가용성 검사가 다시 통과하는지, 5xx 비율이 평소로 돌아왔는지 본다(5~10분). API 검사 대상(`/api/v1/site-settings`)은 CDN이 최대 5분 캐시하므로, 바로 확인하려면 서버 안에서 `curl -fsS http://127.0.0.1:8081/api/v1/site-settings`(`docker compose exec api` 안)를 본다.
- 화면 첫 페이지와 가게 상세를 직접 열어 본다.

## 4. DB 마이그레이션이 함께 배포된 경우

마이그레이션은 앞으로 호환되는 추가형만 하므로([배포 가이드 7.2절](../ops/deployment-guide.md#72-db-마이그레이션-규칙-구축됨-규칙--계획-m6-실행)), 이전 이미지는 새 스키마에서도 돈다. 되돌린 뒤 DB는 그대로 둔다.

- 마이그레이션 자체가 문제(데이터를 잘못 바꿈)였다면 새 마이그레이션으로 고치거나 [DB 복구](restore-database.md)를 쓴다. Flyway 기록을 손으로 고치지 않는다.
- 규칙을 어긴 마이그레이션(열 삭제·이름 변경)이 들어가 이전 이미지가 돌지 않으면, 되돌리지 말고 고친 코드를 빨리 배포하거나 [점검 모드](maintenance-mode.md)로 쓰기를 막는다.

## 5. 이후

- 다음 `main` 배포는 다시 최신 코드를 배포한다. 고치는 PR을 합치기 전까지는 문제 PR을 `git revert`한 PR을 먼저 합쳐 `main`과 운영을 맞춘다(스쿼시 합치기라 PR 하나가 커밋 하나다, [0009](../decisions/0009-squash-merge-and-english-commits.md)).
- 장애였다면 [운영 매뉴얼 6장](../ops/operations-manual.md#6-장애-대응)대로 Issue와 사후 기록을 남긴다.
- 인프라 설정(CloudFront, 보안 그룹, 서버 사양)을 바꾼 Terraform PR이 원인이면 그 PR을 되돌리는 PR을 합친다. 콘솔에서 손으로 고치지 않는다.
