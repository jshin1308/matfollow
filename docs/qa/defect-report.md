# 결함 보고서

| 항목 | 내용 |
| --- | --- |
| 문서 | 검증 · 결함 보고서(Defect Report) |
| 기준 | [ISO/IEC/IEEE 29119-3:2021](https://www.iso.org/standard/79429.html) 8.11 사건 보고(Incident report) |
| 대상 | 맛팔로우의 결함·장애 기록과 처리 절차 |
| 기준 시점 | 2026-12-10 |
| 함께 보는 문서 | [테스트 계획서](test-plan.md), [테스트 케이스 명세서](test-case-specification.md), [제품 백로그](../planning/product-backlog.md), [운영 매뉴얼](../ops/operations-manual.md), [결정 기록 0012](../decisions/0012-track-defects-in-github-issues.md) |

## 1. 목적과 범위

이 문서는 결함 보고서를 어디에, 어떤 항목으로 쓰고, 어떻게 분류·처리하는지 정한다. 결함 보고서 하나하나는 GitHub Issue이고, 이 문서는 그 양식과 절차의 원본이다. 발견한 버그, 그 원인, 조치 내용, 처리 상태를 한 곳에 남겨 아래를 할 수 있게 한다.

- 누가 언제 무엇을 발견했고 어떻게 고쳤는지 나중에 찾는다.
- 같은 결함이 다시 생기지 않게 고칠 때마다 재현 시험을 남긴다.
- 공개 전에 막아야 할 결함이 남았는지 숫자로 본다.

| 다루는 것 | 기록 방식 |
| --- | --- |
| 결함: 기대와 다르게 동작하는 것 | GitHub Issue `type:bug` |
| 장애: 운영 중 서비스 전체나 핵심 기능이 멈춘 것 | GitHub Issue `type:incident` + `docs/incidents/` 사후 기록 |
| 개선·아이디어: 결함이 아닌 새 기능·기존 기능 개선·기술 부채 | 원본은 [제품 백로그](../planning/product-backlog.md)(`IDEA-NNN`). 착수하기로 한 항목만 `type:improvement` 이슈로 만들고 백로그에 이슈 번호를 적는다 |
| 점검: 주기적으로 손으로 하는 테스트 케이스 | GitHub Issue `type:chore`(제목 `[점검] …`) |

다루지 않는 것:

- **가게 정보 오류 제보**(영업시간, 폐업, 위치가 틀림)는 소프트웨어 결함이 아니라 콘텐츠 운영이다. 관리자 화면의 문의·제보 처리(목표 3영업일)로 처리하고 이슈를 만들지 않는다. 같은 오류가 반복되어 원인이 코드(동기화 작업, 표시 로직)로 보이면 그때 `type:bug`를 연다.
- **의존성 갱신**은 Dependabot PR이 맡는다(`dependencies` 라벨). 보안 알림 중 우리 코드를 고쳐야 하는 것만 `type:bug` + `security`로 연다.

## 2. 왜 GitHub Issues인가

요청받은 형식은 "버그 목록 표"였지만, 정적인 표 대신 GitHub Issues를 원본으로 쓴다. 근거는 [결정 기록 0012](../decisions/0012-track-defects-in-github-issues.md)에 있고 요점은 아래와 같다.

| 기준 | Markdown·스프레드시트 표 | GitHub Issues | Jira·Linear 같은 별도 도구 |
| --- | --- | --- | --- |
| 수정과 연결 | 손으로 PR 번호를 적음 | PR 본문의 `Closes #12`로 합칠 때 자동으로 닫힘([GitHub 문서](https://docs.github.com/en/get-started/writing-on-github/working-with-advanced-formatting/using-keywords-in-issues-and-pull-requests)) | 연동 설정 필요 |
| 상태 변경 이력 | 덮어쓰면 사라짐 | 누가 언제 바꿨는지 자동으로 남음 | 남음 |
| 입력 품질 | 칸을 비워도 막을 수 없음 | 이슈 양식의 필수 칸·선택지로 강제([이슈 양식 문법](https://docs.github.com/en/communities/using-templates-to-encourage-useful-issues-and-pull-requests/syntax-for-issue-forms)) | 강제 가능 |
| 관리할 곳 | 저장소 안 | 저장소 안(GitHub는 이미 쓰는 곳) | 플랫폼이 하나 늘어남 |
| 비용 | 없음 | 없음 | 인원에 따라 유료 |
| 동시 편집 | 충돌 | 이슈마다 따로라 충돌 없음 | 충돌 없음 |

설계 문서는 관리할 곳을 클라우드(지금은 AWS, [0025](../decisions/0025-hosting-on-aws.md))·GitHub·Mailgun으로 줄이기로 했고, 규칙은 사람이 아니라 도구가 지키게 하기로 했다. GitHub Issues는 이미 쓰는 곳 안에서 이 둘을 모두 지킨다. 표 형태로 보고 싶으면 [5.3](#53-자주-쓰는-검색)의 검색 주소가 그 역할을 한다.

이 저장소는 개인 계정 저장소라서 GitHub의 이슈 유형(Issue types)은 쓸 수 없다. 이슈 유형은 조직 단위 기능이기 때문이다([이슈 양식 문법](https://docs.github.com/en/communities/using-templates-to-encourage-useful-issues-and-pull-requests/syntax-for-issue-forms)의 `type` 항목). 그래서 종류를 `type:*` 라벨로 나눈다. 조직으로 옮기면 이슈 유형으로 바꾼다.

## 3. 기록 항목

[ISO/IEC/IEEE 29119-3:2021](https://www.iso.org/standard/79429.html) 8.11 사건 보고(incident report)의 항목을 이슈 양식 칸으로 옮겼다. 양식은 `.github/ISSUE_TEMPLATE/`에 있다.

| 29119-3 항목 | 이슈에서 | 필수 |
| --- | --- | --- |
| 고유 식별자 | 이슈 번호(`#n`, 자동) | 예 |
| 시각 정보 | 발견 일시(양식 칸), 이슈 생성·종결 시각(자동) | 예 |
| 보고자 | 이슈 작성자(자동) | 예 |
| 맥락 | 환경(로컬·CI·미리보기·운영), 커밋 또는 리비전, 기기·브라우저, 관련 테스트 케이스(`TC-…`)와 요구사항(`FR-…`) | 환경은 예 |
| 사건 설명 | 재현 절차, 기대 결과, 실제 결과, 로그의 `traceId` | 예 |
| 보고자의 심각도 판단 | 심각도 선택지 → 분류 때 `severity:*` 라벨 | 예 |
| 보고자의 우선순위 판단 | 분류 때 `priority:*` 라벨(보고자는 비워 둠) | 분류 때 |
| 위험 | 영향 범위(사용자·데이터·법적 의무) | S1·S2는 예 |
| 사건 상태 | 열림·닫힘, `status:*` 라벨, 연결된 PR | 자동 |

원인과 조치는 고친 PR과 이슈 마지막 댓글에 남긴다. 닫을 때 마지막 댓글은 아래 형식을 따른다.

```markdown
**원인**: 무엇이 왜 잘못됐는지 한두 문장
**조치**: 고친 PR(#n)과 바꾼 것
**재현 시험**: 추가한 시험 이름(예: `SmokeBehaviorTests#…`) 또는 테스트 케이스 번호
**재발 방지**: 같은 종류를 막는 규칙·검사(없으면 "없음")
```

## 4. 분류 기준

### 4.1 심각도(severity): 얼마나 나쁜가

심각도는 결함 자체의 영향이고 발견한 사람이 먼저 고른다. 운영 매뉴얼의 장애 등급과 맞춘다: 전체 장애 = S1, 부분 장애 = S2이고, S3·S4는 장애가 아닌 결함이다.

| 라벨 | 이름 | 기준 | 예 | 첫 대응 목표 |
| --- | --- | --- | --- | --- |
| `severity:S1` | 치명 | 전체 장애, 데이터 손실·훼손, 보안 침해, 개인정보 유출, 운영 중단 | 지도 홈·가게 상세가 안 열림, 마이그레이션이 데이터를 지움, 남의 문의가 보임, 운영자 전원 로그인 불가 | 알게 된 즉시. 장애 대응 절차 시작 |
| `severity:S2` | 높음 | 핵심 기능 일부가 안 되고 우회가 어려움 | 길찾기 버튼이 동작하지 않음, 근거를 공개할 수 없음, 문의 접수 실패, 매일 인허가 동기화 실패 | 그날 안 |
| `severity:S3` | 보통 | 기능은 되지만 틀리거나 불편하고 우회할 수 있음 | 특정 브라우저에서 목록 정렬이 틀림, 관리자 화면 필터가 URL에 안 남음 | 다음 배포 |
| `severity:S4` | 낮음 | 겉모양·문구 | 오탈자, 간격, 아이콘 정렬 | 여유 있을 때 |

개인정보 유출이 의심되면 심각도와 별개로 운영 매뉴얼의 유출 대응(알게 된 때부터 72시간 안 통지, 개인정보보호법 제34조) 절차를 바로 시작한다.

### 4.2 우선순위(priority): 언제 고치는가

우선순위는 일정 판단이고 분류하는 사람(지금은 소유자)이 정한다. 기본값은 심각도를 따르되, 노출 범위와 시점에 따라 올리거나 내린다(예: 공개 직전의 가게 페이지 S3 결함은 `P1`, 운영자만 보는 화면의 S2 결함은 우회 안내 뒤 `P2`).

| 라벨 | 뜻 | 기본 대응 |
| --- | --- | --- |
| `priority:P0` | 지금 하던 일을 멈추고 고친다 | S1 |
| `priority:P1` | 이번 주 안에 고친다 | S2 |
| `priority:P2` | 이번 마일스톤 안에 고친다 | S3 |
| `priority:P3` | 일정 없음. 다른 일을 하며 같이 고친다 | S4 |

### 4.3 라벨 전체

라벨은 아래가 전부다. 새 라벨이 필요하면 이 표와 [라벨 만들기 명령](#104-라벨-만들기)을 먼저 고친 뒤 저장소에 만든다.

| 묶음 | 라벨 | 쓰임 |
| --- | --- | --- |
| 종류 | `type:bug`, `type:incident`, `type:improvement`, `type:idea`, `type:chore` | 한 이슈에 하나 |
| 심각도 | `severity:S1` ~ `severity:S4` | `type:bug`, `type:incident`에만 |
| 우선순위 | `priority:P0` ~ `priority:P3` | 분류 때 |
| 위치 | `area:web`, `area:api`, `area:db`, `area:jobs`, `area:infra`, `area:ci`, `area:docs` | 고칠 곳. 여러 개 가능 |
| 상태 | `status:triage`(분류 전, 양식이 자동으로 붙임), `status:blocked`(다른 일을 기다림) | 진행 중은 담당자·연결 PR로 본다 |
| 특성 | `security`, `privacy`, `regression`(전에 되던 것), `flaky-test`(가끔 실패하는 시험), `found-in:production`(운영에서 발견) | 해당하면 |
| 자동 | `dependencies`, `java`, `javascript`, `github_actions` | Dependabot이 붙인다. 손대지 않는다 |
| 종결 | GitHub 기본 `duplicate`, `invalid`, `wontfix` | 닫는 이유를 보충할 때 |

요구사항 영역(`MAP`, `PLACE`, `ADMIN` 등 19개)은 라벨로 만들지 않고 양식의 "기능 영역" 선택지와 테스트 케이스 번호로 남긴다. 라벨이 너무 많으면 고르지 않게 되기 때문이다.

## 5. 처리 흐름

```mermaid
stateDiagram-v2
    [*] --> 분류전: 이슈 생성(status:triage)
    분류전 --> 닫힘: 재현 안 됨·중복·결함 아님
    분류전 --> 확인됨: 심각도·우선순위·위치 라벨
    확인됨 --> 수정중: 담당자 지정, fix 브랜치
    수정중 --> 확인됨: 막힘(status:blocked)
    수정중 --> 검증: PR(Closes #n), 재현 시험 포함
    검증 --> 수정중: CI 실패·리뷰 반려
    검증 --> 닫힘: PR 합침(자동 종결)
    닫힘 --> 확인됨: 다시 발생(regression)
    닫힘 --> [*]
```

| 단계 | 하는 일 | 끝나는 조건 | 목표 시간 |
| --- | --- | --- | --- |
| 접수 | 양식으로 이슈를 연다. S1이면 이슈보다 대응이 먼저다(되돌리기·점검 모드) | 이슈 번호가 생김 | S1은 대응 시작 뒤 1시간 안 |
| 분류 | 재현해 보고 `severity`·`priority`·`area` 라벨, `status:triage` 제거 | 라벨이 붙음 | 1영업일(S1·S2는 즉시) |
| 수정 | 최신 `main`에서 `fix/…` 브랜치. **결함을 다시 일으키는 시험부터 쓰고 실패를 확인한 뒤** 고친다 | PR이 열림 | 우선순위대로 |
| 검증 | CI 통과, 관련 테스트 케이스 확인, 화면 결함은 휴대폰·데스크톱 화면 확인 | 리뷰 통과 | |
| 종결 | PR 본문의 `Closes #n`으로 합칠 때 자동으로 닫힘. 마지막 댓글에 원인·조치(3장 형식) | 이슈 닫힘 | |
| 사후 기록 | `type:incident`는 `docs/incidents/`에 사후 기록(무슨 일, 영향, 원인, 다시 막을 방법)을 남기고 이슈를 링크 | 기록 PR 합침 | 장애 종료 뒤 5영업일 |

영업일은 서비스 정책서 POL-OPS-05를 따른다: 토·일·공휴일을 빼고 접수 다음 날부터 센다.

닫는 이유는 GitHub의 닫기 이유를 쓴다: 고쳤으면 "완료(completed)", 고치지 않기로 했으면 "계획 없음(not planned)"과 이유 댓글, 중복이면 원래 이슈 링크와 `duplicate` 라벨.

### 5.1 접수 경로

| 누가 | 어디서 발견 | 어떻게 기록 |
| --- | --- | --- |
| 개발자 | 로컬·CI·리뷰 | 바로 이슈. 같은 PR에서 고칠 결함은 이슈 없이 PR 설명에 적어도 된다 |
| 운영자 | 관리자 화면 사용 중 | 이슈 양식으로 연다. 저장소 권한이 없으면 운영자 대화방에 화면 캡처와 시각을 남기고 소유자가 이슈로 옮긴다 |
| 사용자 | 제보·문의 | 운영자가 문의를 처리하다 소프트웨어 결함이면 이슈를 열고 문의의 공개 번호(`public_id`)만 적는다. 본문·이메일은 옮기지 않는다 |
| 감시 | CloudWatch 알림, Logs Insights로 찾은 새 오류 | S1·S2 수준이면 `type:incident`, 아니면 `type:bug`. 알림 이름과 `traceId`를 적는다 |
| 점검 | 주기 점검 이슈(`type:chore`) | 실패한 항목마다 `type:bug`를 따로 연다 |

### 5.2 결함과 시험의 연결

- 결함 이슈에는 관련 테스트 케이스 번호를 적는다. 케이스가 없었다면 그것이 시험의 빈틈이므로 [테스트 케이스 명세서](test-case-specification.md)에 새 케이스를 더한다.
- 고치는 PR에는 결함을 다시 일으키는 자동 시험을 넣는다(설계 문서 "테스트" 장의 규칙). 자동화할 수 없으면 PR의 `Verification`에 손으로 확인한 절차를 적는다.
- 가끔 실패하는 시험은 `flaky-test`로 열고 바로 고치거나 원인을 기록한다. 시험을 건너뛰거나 지워서 CI를 통과시키지 않는다.

### 5.3 자주 쓰는 검색

정적인 표 대신 아래 검색을 즐겨찾기로 쓴다(저장소 Issues 탭의 검색창에 붙여 넣는다).

| 보고 싶은 것 | 검색 |
| --- | --- |
| 분류 전 | `is:issue is:open label:status:triage` |
| 열린 치명·높음 결함 | `is:issue is:open label:severity:S1,severity:S2` |
| 이번 주에 고칠 것 | `is:issue is:open label:priority:P0,priority:P1` |
| 운영에서 발견한 결함(출시 뒤 새어 나간 결함) | `is:issue label:found-in:production label:type:bug` |
| 재발 결함 | `is:issue label:regression` |
| 가끔 실패하는 시험 | `is:issue is:open label:flaky-test` |
| 보안·개인정보 | `is:issue label:security,privacy` |

## 6. 이슈 작성 규칙

- **개인정보를 쓰지 않는다**: 이메일, 전화번호, 문의 본문, IP, 정확한 위치를 적지 않는다. 화면 캡처의 개인정보는 가린다. 사용자를 가리킬 때는 공개 번호(`public_id`)를 쓴다. 이슈는 개인정보처리시스템 밖이라 접속기록·파기 관리 대상이 아니기 때문이다.
- **비밀 값을 쓰지 않는다**: 토큰, 키, 세션 쿠키 값, 환경 변수 값을 붙이지 않는다. 로그를 붙일 때는 `traceId`와 필요한 줄만 붙인다.
- **보안 취약점**: 저장소가 비공개인 지금은 `type:bug` + `security`로 연다. 저장소를 공개하면 취약점은 공개 이슈로 열지 않고 GitHub의 비공개 취약점 신고(security advisory)와 `/.well-known/security.txt`([RFC 9116](https://www.rfc-editor.org/rfc/rfc9116)) 연락처로 받는다.
- **하나에 하나**: 결함 하나에 이슈 하나. 원인이 같아 보여도 증상이 다르면 따로 열고 서로 링크한다.
- **제목**: 무엇이 어디서 어떻게 틀렸는지. 예: "가게 페이지: 자정 넘는 영업시간이 '휴무'로 보임". 제목 앞에 종류를 붙이지 않는다(라벨이 한다).
- **언어**: 이슈 본문은 한국어. 고치는 PR의 제목·본문은 영어([0009](../decisions/0009-squash-merge-and-english-commits.md)).

## 7. 지표와 점검

설계 문서의 주간 정기 점검(오류 묶음, 느린 쿼리, 비용) 때 함께 본다.

| 지표 | 계산 | 목표(시작값) |
| --- | --- | --- |
| 열린 S1·S2 | 5.3의 검색 건수 | 웹 공개 시 0, 운영 중 0 유지 |
| 분류 대기 | `status:triage` 건수와 가장 오래된 것의 나이 | 1영업일 넘는 것 0 |
| 처리 시간 | 심각도별 생성부터 종결까지(중앙값) | S1 1일, S2 3일, S3 2주 |
| 새어 나간 결함 비율 | 운영에서 발견한 결함 ÷ 전체 결함(월) | 추세가 줄어드는지 본다 |
| 재발 | `regression` 건수(월) | 0. 생기면 재현 시험이 빠진 이유를 본다 |
| 가끔 실패하는 시험 | 열린 `flaky-test` 건수 | 0 |

숫자는 근거 없는 첫 값이고 오픈 3개월 뒤 실측으로 고친다. 웹 공개 판단은 [테스트 계획서 7.9](test-plan.md#79-웹-공개-합격-기준)의 기준(열린 S1·S2가 0건)을 따른다.

## 8. 결함 현황과 이관 전 기록

### 8.1 현황

결함 보고서의 목록은 GitHub Issues가 원본이다. 지금 현황은 [5.3](#53-자주-쓰는-검색)의 검색으로 본다. 기준 시점(2026-12-10)에 열린 결함은 0건이다.

### 8.2 이관 전 기록

이슈 양식을 만들기 전에 찾아서 고친 결함이다. 기록이 흩어지지 않게 여기에 모았다. 앞으로는 이슈로 남긴다.

| 번호 | 발견 | 결함 | 원인 | 조치 | 심각도 | 상태 |
| --- | --- | --- | --- | --- | --- | --- |
| PRE-1 | 설계 단계 ERD 검증(PostgreSQL 16 + PostGIS 3.4) | 일대일 관계 두 곳(가게↔인허가, 관리자↔회원)의 외래 키 방향이 거꾸로 만들어짐 | 생성한 DDL에서 관계 방향이 반대(자세한 원인은 설계 문서에 기록 없음) | ERD에서 방향을 고치고 DDL을 다시 적용해 확인 | S2(데이터 무결성) | 종결 |
| PRE-2 | M2 스모크 시험 이식([PR 141](https://github.com/jshin1308/matfollow/pull/141)) | ERD 도구 `smoke-values.sql`이 자정 넘는 영업(11:00~02:00)을 `closes_next_day` 없이 "정상 행"으로 넣음 | 견본 데이터가 `place_hours_time_check` 규칙과 어긋남 | 막히는 것이 맞는 경우로 바꿔 `SmokeValueTests#overnightHoursNeedClosesNextDay`로 옮김([0010](../decisions/0010-phase1-schema-migration.md)) | S3(시험 데이터) | 종결 |
| PRE-3 | M1 CI 첫 실행 | `main` 푸시에서 바뀐 폴더 찾기가 비공개 저장소의 비교 커밋을 자격 증명 없이 가져오다 실패 | 경로 조건 작업이 푸시 이벤트에서도 돌았음 | 바뀐 폴더 찾기는 PR에서만 돌고 `main` 푸시·머지 큐는 전체 검사(커밋 `34b9e04`, [0007](../decisions/0007-code-format-and-ci-gates.md)) | S2(CI 관문 무력화) | 종결 |

## 9. 기록 예시

양식으로 연 결함 하나가 닫히기까지의 모습이다(가상의 예).

> **제목**: 가게 페이지: 자정 넘는 영업시간이 '휴무'로 보임
> **라벨**: `type:bug` `severity:S3` `priority:P1` `area:web` `found-in:production`
>
> - 발견 일시: 2027-03-14 22:10(KST)
> - 환경: 운영, 리비전 `matfollow-00042`, iPhone Safari
> - 기능 영역 / 테스트 케이스: PLACE / `TC-PLACE-006`
> - 재현 절차: 금요일 22시에 `/p/ab12cd34ef/…`를 연다. 이 가게는 금 18:00~토 02:00 영업이다
> - 기대 결과: "영업 중"
> - 실제 결과: "오늘 휴무"
> - 영향: 심야 영업 가게 전체(약 40곳)에서 틀린 정보. 우회 없음, 다른 화면 정상
>
> **우선순위 판단(소유자)**: S3이지만 공개 3주차 주말을 앞둔 가게 페이지라 `P1`.
>
> **마지막 댓글**
> **원인**: 화면이 `closes_next_day`를 읽지 않고 닫는 시각이 여는 시각보다 이르면 휴무로 판정했다.
> **조치**: #87에서 판정 함수를 고침.
> **재현 시험**: `openingStatus.spec.ts`의 "자정 넘는 영업" 시험, `TC-PLACE-006`에 연결.
> **재발 방지**: `TC-MAP-007`(영업 중 필터)도 같은 함수를 쓰도록 합침.

## 10. 함께 찾은 빈틈과 제안

이 문서를 쓰며 저장소와 대조해 찾은 것이다. 문서·설정으로 고칠 수 있는 것은 이 문서와 같은 PR에서 고쳤고, 코드가 필요한 것은 제안으로 남긴다.

### 10.1 이 PR에서 고친 것

| 빈틈 | 고친 것 |
| --- | --- |
| 결함을 남길 곳과 양식이 없었다 | `.github/ISSUE_TEMPLATE/`에 결함·장애·개선·점검 양식 4개와 `config.yml`(빈 이슈 끔) |
| 라벨이 GitHub 기본값뿐이었다 | 4.3의 라벨 체계를 만들었다 |
| PR과 이슈를 잇는 칸이 PR 템플릿에 없었다 | PR 템플릿 `Changes`에 `Closes #` 안내를 더했다 |
| 검증 문서가 없었다 | `docs/qa/`에 테스트 계획서, 테스트 케이스 명세서, 결함 보고서 |
| 요구사항에서 시험으로 가는 추적이 없었다 | 테스트 케이스 명세서 5.3 추적표. Phase 1 요구사항 148개 모두 케이스에 연결 |
| 이슈 이전에 고친 결함이 흩어져 있었다 | 8.2 이관 전 기록 |
| 결함 관리 방식의 결정이 기록되지 않았다 | [0012](../decisions/0012-track-defects-in-github-issues.md) |
| README 폴더 설명에 `docs/qa/`가 없었다 | README 폴더 표에 더했다 |

### 10.2 코드가 필요한 제안

| 제안 | 이유 | 언제 |
| --- | --- | --- |
| CI가 시험에 실패하면 Surefire 보고서(`api/target/surefire-reports/`)를 작업 결과물로 올린다(`actions/upload-artifact`, 커밋 SHA 고정) | 지금은 실패 원인을 CI 로그에서만 볼 수 있어 결함 이슈에 붙일 근거가 짧다 | 다음 CI 변경 PR |
| 테스트 케이스 명세서의 시험 이름이 실제 시험 메서드와 맞는지 CI에서 대조하는 작은 검사 | 시험 이름을 바꾸면 문서가 조용히 어긋난다. 지금은 PR 리뷰로만 막는다 | M3 이후(시험 수가 늘 때) |
| 형식 검사처럼 `gitleaks`·`vue/no-v-html`이 실제로 막는지 실패 확인 PR을 한 번씩 해 본다(`TC-SEC-010`, `TC-SEC-012`) | 도구가 켜져 있다는 것과 막는다는 것은 다르다. M1에서 형식 검사만 이렇게 확인했다 | M5 전 |
| 웹 시험 도구(Vitest, Playwright, axe)를 `web/`에 더하고 CI `web` 작업에 시험 단계를 둔다 | 3장의 화면 부품·화면 흐름 시험이 아직 돌 곳이 없다 | M5(계획대로) |
| 권한 시험표를 데이터로 둔 매개변수 시험(`@ParameterizedTest`)과 "권한 이름 없는 운영 API 금지" 검사 | `TC-AUTH-013`, `TC-AUTH-014` | M4(계획대로) |

### 10.3 설계 문서에서 찾은 어긋남

설계 문서는 저장소 밖에 있어 이 PR에서 고치지 않았다. 설계 문서를 고치거나, 결정 기록이 원본이라는 규칙대로 그대로 두되 아래를 알고 읽는다.

| 위치 | 어긋남 | 맞는 내용 |
| --- | --- | --- |
| "개발 표준" 표의 Cloud SQL 연결 행 | 기준 문서 링크가 Supabase의 Postgres 연결 문서를 가리킨다 | Cloud SQL Java 커넥터 공식 문서(DB를 Supabase에서 Cloud SQL로 바꾸며 남은 링크) |
| "테스트" 장 DB 시험 | ERD 단계 잘못된 값 시험이 "현재 22가지"라고 적혀 있다 | 옮긴 시험은 잘못된 값 6가지(Phase 2 표를 쓰는 4가지는 미룸)와 동작 규칙 20가지([0010](../decisions/0010-phase1-schema-migration.md), 테스트 케이스 명세서 6.1·7장) |
| "저장소·개발 규칙" 장 | 합치는 방식이 merge commit, 커밋 본문은 한국어 | 스쿼시 합치기, 영어 커밋([0009](../decisions/0009-squash-merge-and-english-commits.md)가 대체) |

### 10.4 라벨 만들기

라벨은 저장소 설정이라 파일로 남지 않는다. 처음 한 번 아래 명령으로 만들었고, 새 저장소나 포크에서 다시 만들 때 쓴다. 이미 있으면 `--force`가 색과 설명을 맞춘다.

```bash
label() { gh label create "$1" --color "$2" --description "$3" --force; }
label "type:bug"            d73a4a "기대와 다르게 동작하는 결함"
label "type:incident"       b60205 "운영 중 전체·부분 장애(사후 기록 필요)"
label "type:improvement"    a2eeef "착수하기로 한 기존 기능 개선·기술 부채"
label "type:idea"           c5def5 "검토용 아이디어 이슈(원본은 제품 백로그)"
label "type:chore"          ededed "주기 점검·유지 작업"
label "severity:S1"         b60205 "치명: 전체 장애, 데이터 손실, 보안·개인정보 사고"
label "severity:S2"         d93f0b "높음: 핵심 기능 일부 불가, 우회 어려움"
label "severity:S3"         fbca04 "보통: 틀리거나 불편하지만 우회 가능"
label "severity:S4"         c2e0c6 "낮음: 겉모양·문구"
label "priority:P0"         5c0011 "지금 멈추고 고친다"
label "priority:P1"         a50021 "이번 주 안"
label "priority:P2"         e99695 "이번 마일스톤 안"
label "priority:P3"         f9d0c4 "일정 없음"
label "area:web"            1d76db "Nuxt 웹"
label "area:api"            0e8a16 "Spring API"
label "area:db"             006b75 "마이그레이션·DB"
label "area:jobs"           5319e7 "정기 작업"
label "area:infra"          0052cc "AWS·Terraform·배포"
label "area:ci"             bfd4f2 "GitHub Actions·도구"
label "area:docs"           0075ca "문서"
label "status:triage"       fef2c0 "분류 전"
label "status:blocked"      000000 "다른 일을 기다림"
label "security"            ee0701 "보안"
label "privacy"             7057ff "개인정보"
label "regression"          d4c5f9 "전에 되던 것이 깨짐"
label "flaky-test"          cccccc "가끔 실패하는 시험"
label "found-in:production" 3e4b9e "운영에서 발견"
```

GitHub 기본 라벨 중 `bug`, `enhancement`, `documentation`, `question`, `good first issue`, `help wanted`, `accessibility`는 `type:*`·`area:*`와 겹친다. 쓰는 이슈가 없으므로 지워도 되지만, 저장소 설정 변경이라 소유자가 정한다. `dependencies`, `java`, `duplicate`, `invalid`, `wontfix`는 남긴다.

## 변경 이력

| 날짜 | 내용 |
| --- | --- |
| 2026-12-10 | 처음 작성(29119-3 8.11 항목). 이관 전 결함 3건 기록 |
