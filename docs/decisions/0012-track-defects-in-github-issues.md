---
status: accepted
date: 2026-12-10
---

# 결함은 GitHub Issues에 양식과 라벨로 기록한다

## 맥락과 문제

발견한 결함의 원인·조치·처리 상태를 남길 곳이 없었다. 처음 요청은 "버그 목록 표" 형태의 문서였다. 개발 1인·운영 2인으로 시작해 둘 다 늘어날 것을 전제로 하므로, 사람이 손으로 맞추지 않아도 수정 PR과 이어지고 이력이 남는 방식이 필요하다. 설계는 관리할 곳을 Google Cloud·GitHub·Mailgun으로 줄이고, 규칙은 도구가 지키게 하기로 했다.

## 고려한 선택지

- 저장소 안 Markdown 표(또는 스프레드시트)
- GitHub Issues + 이슈 양식 + 라벨
- Jira·Linear 같은 별도 이슈 관리 도구

## 결정

고른 것: "GitHub Issues + 이슈 양식 + 라벨". 이유:

- PR 본문의 `Closes #n`으로 합칠 때 이슈가 자동으로 닫혀 수정과 결함이 이어진다([GitHub: 키워드로 이슈 잇기](https://docs.github.com/en/get-started/writing-on-github/working-with-advanced-formatting/using-keywords-in-issues-and-pull-requests)).
- 이슈 양식(YAML)의 필수 칸과 선택지로 기록 항목을 강제한다([GitHub: 이슈 양식 문법](https://docs.github.com/en/communities/using-templates-to-encourage-useful-issues-and-pull-requests/syntax-for-issue-forms)). 항목은 ISO/IEC/IEEE 29119-3:2021 8.11 사건 보고를 따른다.
- 이미 쓰는 플랫폼이라 관리할 곳이 늘지 않고 비용이 없다.

정한 것:

- 양식은 `.github/ISSUE_TEMPLATE/`의 결함·장애·개선 착수·정기 점검 네 개. 빈 이슈는 끈다.
- 종류는 `type:*` 라벨로 나눈다. GitHub 이슈 유형은 조직 저장소에서만 쓸 수 있어서다. 조직으로 옮기면 이슈 유형으로 바꾼다.
- 심각도 `severity:S1~S4`는 운영 매뉴얼의 장애 등급과 맞춘다(전체 장애 = S1, 부분 장애 = S2). 우선순위는 `priority:P0~P3`.
- 아이디어·개선의 원본은 제품 백로그이고, 착수한 것만 `type:improvement` 이슈로 만든다.
- 이슈에는 개인정보와 비밀 값을 쓰지 않는다.

라벨 전체, 처리 흐름, 작성 규칙은 [`docs/qa/defect-report.md`](../qa/defect-report.md)에 있다.

### 결과

- 좋은 점: 결함·수정·시험이 서로 링크로 이어지고, 상태 변경 이력이 자동으로 남는다.
- 나쁜 점: 라벨은 저장소 설정이라 파일로 버전 관리되지 않는다. 라벨 목록과 만드는 명령을 문서에 두어 보완한다. 저장소 권한이 없는 운영자는 소유자를 거쳐 이슈를 연다.

### 확인 방법

- 새 이슈 화면에 양식 네 개만 보이는지(관리자에게는 빈 이슈도 보임).
- 결함 수정 PR에 `Closes #n`과 재현 시험이 있는지 PR 리뷰에서 확인한다.
