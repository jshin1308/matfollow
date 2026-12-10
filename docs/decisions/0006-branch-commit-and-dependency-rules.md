---
status: accepted(커밋 언어와 합치기 방식은 0009로 대체)
date: 2026-12-10
---

# 브랜치·커밋·의존성 규칙

## 맥락과 문제

1인 개발로 시작하지만 사람이 늘어도 같은 규칙으로 일해야 한다. 사람이 지키는 규칙보다 도구가 막는 규칙을 고른다.

## 고려한 선택지

- 공개 표준: GitHub flow, Conventional Commits, merge commit
- Git flow, squash merge 등 다른 흐름

## 결정

고른 것: 공개 표준.

- 브랜치: GitHub flow. `main`은 보호(직접 푸시 금지, PR과 CI 통과 필수)하고, `feat/…`·`fix/…`·`refactor/…`·`docs/…`·`chore/…`처럼 짧게 사는 브랜치에서 일한다. 개발자가 2명 이상이 되면 리뷰 1명 승인도 필수로 켠다.
- 커밋: [Conventional Commits](https://www.conventionalcommits.org/) 형식(`feat: …`), 본문은 한국어.
- PR 본문: `변경`·`검증`·`운영 영향` 세 칸(`.github/pull_request_template.md`). 리팩터링·동작 변경·의존성 변경은 PR을 나눈다.
- 합치기: merge commit. 되돌릴 때는 merge 커밋을 `git revert` 한다.
- 의존성: 호환이 확인된 최신 안정 버전만(마일스톤·RC·베타 금지). Spring Boot가 관리하는 라이브러리는 버전을 적지 않는다. 화면은 npm 하나와 `package-lock.json`. 라이선스는 MIT·Apache-2.0·BSD 사용, GPL 계열은 검토. Dependabot이 갱신 PR을 열고 CI를 통과한 것만 합친다.

### 결과

- 좋은 점: 커밋 기록만으로 변경 종류를 알 수 있고, merge 커밋 하나로 되돌릴 수 있다.
- 나쁜 점: PR 안의 커밋이 모두 남으므로 커밋 하나하나를 형식대로 써야 한다.

### 확인 방법

- `main` 브랜치 보호에서 필수 검사 `CI 통과`를 지정한다.
- `.github/dependabot.yml`(Maven·npm·Actions, 매주).
