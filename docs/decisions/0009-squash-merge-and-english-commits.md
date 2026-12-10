---
status: accepted
date: 2026-12-10
---

# 스쿼시 합치기와 영어 커밋 메시지

[0006](0006-branch-commit-and-dependency-rules.md)의 "커밋 본문은 한국어", "합치기는 merge commit" 두 항목을 이 기록이 대체한다. 0006의 나머지 규칙은 그대로다.

## 맥락과 문제

2026-12-10 사용자 결정으로 저장소 설정을 스쿼시 합치기만 허용하도록 바꿨다(merge commit·rebase 끔). 기본 스쿼시 메시지는 PR 제목과 본문이고, 합친 브랜치는 자동으로 지운다. 이제 PR 제목과 본문이 `main`의 커밋 메시지가 된다. 같은 날 커밋 메시지는 영어로 쓰기로 했다.

## 고려한 선택지

- 스쿼시 합치기 + 영어 커밋 메시지·PR 제목·PR 본문
- merge commit 유지 + 한국어 커밋 본문(0006)

## 결정

고른 것: "스쿼시 합치기 + 영어". 이유: `main`에 PR 하나가 커밋 하나로 남아 기록이 짧고, 되돌리기도 커밋 하나를 `git revert` 하면 된다.

- 커밋 메시지: [Conventional Commits](https://www.conventionalcommits.org/) 형식, 제목과 본문 모두 영어.
- PR 제목: Conventional Commits 형식의 영어. 합치면 `main`의 커밋 제목이 된다.
- PR 본문: 영어. 칸은 0006의 세 칸을 그대로 영어로 쓴다: `Changes`(변경), `Verification`(검증), `Operational impact`(운영 영향).
- 합치기: 스쿼시만. 합친 브랜치는 자동으로 지워진다.
- 결정 기록·README·CLAUDE.md·코드 주석·화면 문구는 지금처럼 한국어로 쓴다.

### 결과

- 좋은 점: `main` 기록이 PR 단위로 정리된다.
- 나쁜 점: PR 안의 중간 커밋은 `main`에 남지 않는다. 자세한 기록은 PR에서 본다.

### 확인 방법

- 저장소 설정(스쿼시만 허용)과 `.github/pull_request_template.md`의 영어 칸.
