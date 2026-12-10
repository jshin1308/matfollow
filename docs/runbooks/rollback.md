# 되돌리기

| 항목 | 내용 |
| --- | --- |
| 상태 | [계획 M6] |
| 언제 쓰나 | 배포 직후 오류율·지연이 늘었거나 기능이 깨졌을 때. 원인을 찾기 전에 먼저 되돌린다 |
| 알아차리는 신호 | 알림 "5xx 급증"·"지연"·"가용성 검사 실패"가 배포 직후에 옴 |
| 영향 | 되돌리는 동안 영향 없음(트래픽 전환만) |
| 필요한 권한 | `roles/run.developer` 이상의 소유자 계정 |
| 예상 시간 | 5분(확인 포함 15분) |
| 더 올릴 곳(에스컬레이션) | 되돌려도 낫지 않으면 배포 문제가 아니다. 운영 매뉴얼 4.3절로 원인 찾기 |

웹(Nuxt)과 API(Spring)는 Cloud Run 한 리비전에 함께 들어 있어 함께 되돌아간다([0005](../decisions/0005-hosting-on-google-cloud.md)). 되돌리기는 트래픽을 옮기는 것이라 몇 초 안에 끝나고, 새로 빌드하지 않는다.

## 1. 되돌릴 리비전 찾기

```bash
gcloud run revisions list --service=matfollow --region=asia-northeast3 --limit=5
```

- 맨 위가 지금 리비전이다. 그 아래에서 문제가 없던 마지막 리비전을 고른다.
- GitHub Actions 배포 기록(작업 요약)의 리비전 이름과 커밋 SHA로 어느 PR인지 확인한다.

## 2. 트래픽 옮기기

```bash
gcloud run services update-traffic matfollow --region=asia-northeast3 \
  --to-revisions=<이전 리비전>=100
```

이 명령은 바로 적용되고 배포 검사를 다시 돌리지 않는다([Cloud Run 롤백 문서](https://docs.cloud.google.com/run/docs/rollouts-rollbacks-traffic-migration)). 콘솔에서는 Cloud Run → `matfollow` → 리비전 → 트래픽 관리에서 같은 일을 한다.

## 3. 확인

- 가용성 검사가 다시 통과하는지, 5xx 비율과 p95가 평소로 돌아왔는지 본다(5~10분). API 검사 대상(`/api/v1/site-settings`)은 CDN이 최대 5분 캐시하므로, 바로 확인하려면 Cloud Run 요청 지표를 본다.
- 화면 첫 페이지와 가게 상세를 직접 열어 본다.

## 4. DB 마이그레이션이 함께 배포된 경우

마이그레이션은 앞으로 호환되는 추가형만 하므로([배포 가이드 7.2절](../ops/deployment-guide.md#72-db-마이그레이션-규칙-구축됨-규칙--계획-m6-job)), 이전 리비전은 새 스키마에서도 돈다. 되돌린 뒤 DB는 그대로 둔다.

- 마이그레이션 자체가 문제(데이터를 잘못 바꿈)였다면 새 마이그레이션으로 고치거나 [DB 복구](restore-database.md)를 쓴다. Flyway 기록을 손으로 고치지 않는다.
- 규칙을 어긴 마이그레이션(열 삭제·이름 변경)이 들어가 이전 리비전이 돌지 않으면, 되돌리지 말고 고친 코드를 빨리 배포하거나 [점검 모드](maintenance-mode.md)로 쓰기를 막는다.

## 5. 이후

- 다음 `main` 배포는 다시 최신 리비전으로 트래픽을 보낸다. 고치는 PR을 합치기 전까지는 문제 PR을 `git revert`한 PR을 먼저 합쳐 `main`과 운영을 맞춘다(스쿼시 합치기라 PR 하나가 커밋 하나다, [0009](../decisions/0009-squash-merge-and-english-commits.md)).
- 장애였다면 [운영 매뉴얼 6장](../ops/operations-manual.md#6-장애-대응)대로 Issue와 사후 기록을 남긴다.
- Firebase Hosting 설정을 바꾼 배포였다면 Firebase 콘솔의 Hosting 기록에서 이전 버전으로 롤백한다.
