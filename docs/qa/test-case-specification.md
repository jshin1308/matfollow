# 테스트 케이스 명세서

| 항목 | 내용 |
| --- | --- |
| 문서 | 검증 · 테스트 케이스 명세서(Test Case Specification) |
| 기준 | [ISO/IEC/IEEE 29119-3:2021](https://www.iso.org/standard/79429.html) 8.3 테스트 케이스 명세 |
| 대상 | 맛팔로우 Phase 1(웹 공개까지)과 개발 1단계 기초 |
| 기준 시점 | 2026-12-10, `main`에 [PR 142](https://github.com/jshin1308/matfollow/pull/142)(API 공통 틀 1차)와 기획·UX·설계 문서를 합친 뒤 |
| 함께 보는 문서 | [테스트 계획서](test-plan.md), [요구사항 명세서](../planning/software-requirements-specification.md), [결함 보고서](defect-report.md), [결정 기록](../decisions/README.md) |

## 1. 목적과 범위

이 문서는 기능마다 무엇을 어떤 입력으로 시험하고 어떤 결과를 기대하는지 정한다. 목표는 세 가지다.

1. 요구사항마다 그것을 확인하는 테스트 케이스가 있다(요구사항 추적).
2. 테스트 케이스마다 그것을 실제로 돌리는 자동 시험이 있거나, 없으면 언제 만들지 또는 왜 손으로 하는지 적혀 있다.
3. 새 기능·결함 수정이 이 문서에 한 줄을 더하는 것으로 시작한다.

범위는 Phase 1이다. 회원 기능(로그인 회원, 리뷰, 리스트, 맛팔, 알림함), 앱, 해외 가게는 Phase 2에 이 문서에 더한다. 단, Phase 2 표와 함께 옮기기로 한 DB 시험 네 가지는 [7장](#7-phase-2로-미룬-시험)에 남겨 둔다.

이 문서는 시험의 "무엇"을 적는 목록이고, 시험 코드가 "어떻게"의 원본이다. 자동 시험이 있는 케이스는 시험 이름만 가리키고 SQL·코드를 옮겨 적지 않는다(같은 사실을 두 곳에 쓰지 않는다는 [저장소 문서 규칙](../decisions/README.md)).

## 2. 기준과 용어

| 기준 | 이 문서에서 쓰는 곳 |
| --- | --- |
| [ISO/IEC/IEEE 29119-3:2021](https://www.iso.org/standard/79429.html) 시험 문서(8.3 테스트 케이스 명세) | 케이스 항목(사전 조건, 입력, 예상 결과, 추적)을 이 규격의 테스트 케이스 명세 항목에 맞춘다 |
| ISTQB 용어집 | 테스트 케이스, 시험 수준, 동등 분할, 경계값 분석, 결정 테이블, 상태 전이 같은 용어 |
| 설계 문서 "테스트" 장 | 시험 수준과 도구, 권한 시험표, DB 시험 규칙 |
| [Spring Boot 테스트](https://docs.spring.io/spring-boot/reference/testing/index.html), [Nuxt 테스트](https://nuxt.com/docs/4.x/getting-started/testing), [Testcontainers](https://java.testcontainers.org/) | 도구별 시험 작성 방식 |
| [OWASP ASVS 5.0.0](https://owasp.org/www-project-application-security-verification-standard/) 레벨 2 | 인증·세션·접근 제어·입력 검증 케이스의 기준 |
| [Core Web Vitals](https://web.dev/articles/vitals) | 웹 성능 케이스의 기준값 |

용어:

- **테스트 케이스(TC)**: 사전 조건, 입력, 예상 결과를 갖춘 시험 하나. 자동 시험의 메서드 하나 또는 손으로 하는 확인 하나와 대응한다.
- **시험 수준**: 단위, 웹 계층, DB 통합, API 통합, 모듈 경계, 화면 부품, 화면 흐름, 비기능(성능·부하·접근성). 설계 문서의 시험 표와 같다.
- **막히는 경우 / 통과하는 경우**: DB 제약 시험에서 잘못된 값이 제약 이름으로 거부되는 경우와 바른 값이 저장되는 경우. 새 제약을 만들면 둘을 하나씩 더한다.

## 3. 시험 수준

시험 수준(단위, 웹 계층, DB 통합, API 통합, 모듈 경계, 화면 부품, 화면 흐름, API 계약, 웹 성능, 부하, 운영 확인, 인수), 도구, 시험 환경, 기기·브라우저는 [테스트 계획서 7장](test-plan.md#7-시험-전략)에 있다. 이 문서의 "수준" 칸은 그 이름을 쓴다.

## 4. 테스트 케이스 작성 규칙

### 4.1 번호

`TC-<영역>-<세 자리>`. 영역은 요구사항 명세서와 같은 코드를 쓴다.

| 코드 | 영역 | 코드 | 영역 |
| --- | --- | --- | --- |
| `MAP` | 지도 홈 | `ADMIN` | 관리자 화면·근거 입력 |
| `PLACE` | 가게 페이지 | `AUTH` | 운영자 로그인·세션·권한 |
| `PAGE` | 영상·출연자·지역 페이지 | `DATA` | 데이터(DB 규칙, 인허가 적재·동기화) |
| `FIND` | 영상 링크로 찾기 | `SEO` | 검색 노출·주소·캐시 |
| `SEARCH` | 검색 | `SEC` | 보안 |
| `SAVE` | 기기 저장 | `PRIV` | 개인정보 |
| `SHARE` | 공유 | `PERF` | 성능 |
| `INQ` | 제보·문의 | `OPS` | 운영·배포·관측 |
| `EVT` | 행동 로그·지표 | `A11Y` | 접근성 |
|  |  | `COMPAT` | 호환성(기기·브라우저) |

API 공통 틀(버전, 오류 형식, 설정, 로그)은 특정 기능 영역이 아니라서 `OPS`(관측)와 `SEC`(오류 응답 노출)에 나눠 둔다.

번호는 지우지 않는다. 케이스가 필요 없어지면 상태를 `폐기`로 바꾸고 이유를 적는다. 결함·이슈에서 번호로 가리키기 때문이다.

### 4.2 항목

29119-3 8.3.3이 테스트 케이스마다 요구하는 항목을 아래 칸으로 옮겼다.

| 항목 | 29119-3 항목 | 내용 |
| --- | --- | --- |
| 번호 | 고유 식별자 | `TC-<영역>-NNN` |
| 요구사항 | 추적(시험 근거) | 요구사항 명세서의 번호(`FR-…`, `NFR-…`). 여러 개면 쉼표. 번호가 없는 설계 규칙은 `SRS 3.5`처럼 절 번호, 기대값이 서비스 정책서에서 오면 `POL-…`도 함께 |
| 시험 조건 | 목적 | 무엇을 확인하는지 한 문장 |
| 사전 조건 | 사전 조건 | 시험 전에 갖춰야 할 데이터·상태. 표마다 공통 사전 조건은 표 위에 적는다 |
| 입력값 | 입력 | 대표 입력. 경계값은 경계 양쪽을 모두 적는다 |
| 예상 결과 | 예상 결과 | 관찰할 수 있는 결과(상태 코드, 제약 이름, 화면 문구, 행 수) |
| 수준 | (이 저장소 추가) | 3장의 시험 수준 |
| 우선순위 | 우선순위 | 요구사항의 MoSCoW를 따른다. `M`(Must)인 케이스가 실패하면 공개하지 않는다 |
| 자동 시험 / 상태 | (이 저장소 추가) | 자동 시험 이름(`클래스#메서드`) 또는 아래 상태 |

29119-3이 시험 절차(8.4)와 실행 기록에 두는 실제 결과와 판정(통과·실패)은 이 문서에 쓰지 않는다. 자동 시험은 CI 실행 기록이, 손으로 하는 케이스는 점검 이슈가 그 기록이다(8장).

상태:

| 상태 | 뜻 |
| --- | --- |
| `자동` | `main`에 자동 시험이 있고 CI에서 돈다 |
| `자동(PR n)` | 열린 PR에 자동 시험이 있다. 합치면 `자동`으로 바꾼다 |
| `예정 Mn` / `예정 n단계` | 아직 기능이 없다. 그 마일스톤·개발 단계에서 자동 시험을 만든다 |
| `수동` | 자동화할 수 없거나 비용이 맞지 않아 손으로 확인한다. 확인 방법과 주기를 적는다 |
| `폐기` | 더 쓰지 않는다. 이유를 적는다 |

### 4.3 케이스를 고르는 방법

ISTQB의 블랙박스 기법 네 가지를 쓴다. 케이스 수를 늘리기보다 규칙마다 실패할 수 있는 지점을 하나씩 짚는 것이 목적이다.

- **동등 분할**: 값의 무리마다 대표값 하나(예: 로그인 공급자 `kakao`는 통과, 목록에 없는 `facebook`은 거부).
- **경계값 분석**: 경계 바로 안과 밖(예: 요일 1·7은 통과, 0·8은 거부. `pageSize` 100은 그대로, 101은 100으로).
- **결정 테이블**: 조건이 겹치는 규칙(예: 권한 시험표의 사용자 4종 × API).
- **상태 전이**: 상태가 바뀌는 규칙(예: 근거 `draft → published → unlinked → 다시 published`, 문의 `접수 → 처리`).

DB 제약은 "막히는 경우 하나 + 통과하는 경우 하나"를 최소로 한다. 막히는 경우는 오류 문구가 아니라 **제약 이름**으로 확인한다(`DbTestSupport.assertViolates`). 오류 문구는 PostgreSQL 버전·언어 설정에 따라 바뀌기 때문이다.

## 5. 시험 커버리지와 요구사항 추적

### 5.1 시험 커버리지 항목

29119-3 8.3.2의 시험 커버리지 항목은 이 문서에서 두 가지다.

1. [요구사항 명세서](../planning/software-requirements-specification.md)의 Phase 1 요구사항 148개(기능 `FR-…`, 비기능 `NFR-…`). 요구사항마다 테스트 케이스가 하나 이상 있어야 한다.
2. 요구사항 번호가 없는 설계 규칙: 요구사항 명세서 3.1(외부 인터페이스), 3.5(논리 데이터), 3.6(설계 제약), 1.3.2(제약). 표의 요구사항 칸에 `SRS 3.5`처럼 절 번호로 적는다.

[테스트 계획서 6장](test-plan.md#6-위험-목록)의 위험(R1~R13)도 커버리지 항목이며, 위험마다 대응 케이스를 그 표에 적었다.

기준 시점(2026-12-10)에 Phase 1 요구사항 148개가 모두 케이스 하나 이상에 연결되어 있다. Phase 2 요구사항 17개(FR-MAP-08, FR-PLACE-14, FR-PAGE-05, FR-FIND-05, FR-SEARCH-04, FR-SAVE-03, FR-SAVE-04, FR-INQ-07, FR-ADMIN-39, FR-AUTH-07, FR-AUTH-08, FR-AUTH-09, FR-AUTH-10, FR-DATA-08, FR-DATA-09, FR-DATA-10, NFR-A11Y-04)는 Phase 2에 케이스를 더한다.

### 5.2 영역별 케이스 수

케이스를 더하거나 상태를 바꾸면 이 표도 고친다.

| 영역 | 케이스 | 자동 | 자동(PR) | 예정 | 수동 |
| --- | ---: | ---: | ---: | ---: | ---: |
| DATA | 69 | 63 | 0 | 6 | 0 |
| OPS | 27 | 15 | 0 | 6 | 6 |
| SEC | 17 | 2 | 0 | 13 | 2 |
| AUTH | 21 | 20 | 0 | 1 | 0 |
| ADMIN | 35 | 1 | 0 | 34 | 0 |
| INQ | 14 | 0 | 0 | 14 | 0 |
| MAP | 12 | 0 | 0 | 12 | 0 |
| PLACE | 14 | 0 | 0 | 14 | 0 |
| PAGE | 7 | 0 | 0 | 7 | 0 |
| FIND | 4 | 0 | 0 | 4 | 0 |
| SEARCH | 6 | 0 | 0 | 6 | 0 |
| SAVE | 3 | 0 | 0 | 3 | 0 |
| SHARE | 4 | 0 | 0 | 4 | 0 |
| SEO | 10 | 0 | 0 | 9 | 1 |
| PRIV | 8 | 0 | 0 | 5 | 3 |
| EVT | 7 | 0 | 0 | 7 | 0 |
| PERF | 6 | 0 | 0 | 3 | 3 |
| A11Y | 3 | 0 | 0 | 2 | 1 |
| COMPAT | 4 | 0 | 0 | 2 | 2 |
| 합계 | 271 | 101 | 0 | 152 | 18 |

### 5.3 요구사항 추적표

요구사항에서 테스트 케이스로 가는 방향이다. 케이스에서 요구사항으로 가는 방향은 6장 표의 요구사항 칸이다. 요구사항 내용은 요구사항 명세서의 요약이고, 원본은 그 문서다.

| 요구사항 | 내용 | 우선 | 테스트 케이스 |
| --- | --- | --- | --- |
| FR-MAP-01 | 첫 화면(`/`)은 지도 홈이고, 근거가 공개된 가게를 핀으로 보인다 | M | TC-MAP-003, TC-MAP-004 |
| FR-MAP-02 | "내 위치"를 누르면 위치 권한을 묻고, 허용하면 내 주변을, 허용하지 않으면 서울 중심을 보인다 | M | TC-MAP-001 |
| FR-MAP-03 | 위쪽에 검색창과 필터(유튜버, 음식 종류, 영업 중)를 둔다 | M | TC-MAP-005, TC-MAP-007 |
| FR-MAP-04 | 지도 아래 목록은 지도와 같은 조건(영역·필터)의 가게를 근거 수 순·가까운 순으로 보인다 | M | TC-MAP-005, TC-MAP-006, TC-MAP-012 |
| FR-MAP-05 | 핀이 많으면 화면에서 묶어 보인다 | S | TC-MAP-009 |
| FR-MAP-06 | 휴대폰은 지도 전체 화면 + 아래 시트(접힘·반·전체), 넓은 화면은 왼쪽 목록·상세와 오른쪽 지도 | M | TC-MAP-010 |
| FR-MAP-07 | 지도 스타일은 라이트·다크 두 벌이고 화면 모드를 따른다 | S | TC-MAP-011 |
| FR-PLACE-01 | 가게 페이지(`/p/{번호}/{상호}`)를 서버에서 그린다 | M | TC-PLACE-010 |
| FR-PLACE-02 | 위쪽에 근거(누가 어떤 영상에서 다녀갔는지)를 보인다 | M | TC-PLACE-002, TC-PLACE-009 |
| FR-PLACE-03 | 영상은 가게가 나오는 장면부터 재생한다 | M | TC-PLACE-002 |
| FR-PLACE-04 | 광고 표시가 있는 영상에는 "광고 표시" 배지를 붙인다 | M | TC-PLACE-003 |
| FR-PLACE-05 | 작은 지도, 주소 복사, 영업시간(오늘 요일부터), 메뉴를 보인다 | M | TC-DATA-034, TC-DATA-035, TC-PLACE-006 |
| FR-PLACE-06 | "마지막 확인일"을 보인다 | M | TC-PLACE-011, TC-SEO-006 |
| FR-PLACE-07 | 화면 아래에 길찾기·예약·공유 버튼을 고정한다 | M | TC-PLACE-001, TC-PLACE-004 |
| FR-PLACE-08 | 길찾기는 카카오맵·네이버 지도·T맵 중 골라 외부 앱으로 넘기고, 고른 앱을 기기에 기억한다 | M | TC-PLACE-001, TC-PLACE-005 |
| FR-PLACE-09 | "카카오맵·네이버 지도에서 보기" 외부 링크를 둔다 | S | TC-PLACE-012 |
| FR-PLACE-10 | 폐업 가게는 페이지를 남기고 폐업 표시와 근처 다른 근거 가게를 보인다 | M | TC-PLACE-007 |
| FR-PLACE-11 | 숨김 조치 중인 가게는 404를 준다 | M | TC-PLACE-008 |
| FR-PLACE-12 | "가게 관계자 문의" 버튼을 둔다 | M | TC-PLACE-013 |
| FR-PLACE-13 | "정보 수정 제안" 버튼을 둔다 | S | TC-PLACE-014 |
| FR-PAGE-01 | 영상 페이지(`/v/{번호}`, "이 영상 속 맛집")를 서버에서 그린다 | M | TC-PAGE-001, TC-PAGE-004 |
| FR-PAGE-02 | 출연자 페이지(`/c/{번호}/{이름}`)를 서버에서 그린다 | M | TC-PAGE-002, TC-PAGE-005 |
| FR-PAGE-03 | 지역 페이지(`/area/{시도}/{시군구}`)를 서버에서 그린다 | S | TC-PAGE-003 |
| FR-PAGE-04 | 약관(`/terms`), 개인정보 처리방침(`/privacy`), 공지(`/notices`) 페이지를 둔다 | M | TC-PAGE-006 |
| FR-PAGE-06 | 모든 화면에 로딩·빈 상태·오류·권한 없음·성공 상태가 있다 | M | TC-PAGE-007 |
| FR-FIND-01 | 영상 주소를 붙여 넣으면(`/find?url=`) 그 영상에 나온 가게로 안내한다 | M | TC-FIND-001 |
| FR-FIND-02 | YouTube 주소 형식을 모두 해석한다 | M | TC-FIND-002 |
| FR-FIND-03 | 아직 없는 영상이면 "아직 등록되지 않은 영상이에요"와 제보 버튼을 보인다 | M | TC-FIND-003 |
| FR-FIND-04 | 해석할 수 없는 주소는 지원하는 형식을 안내한다 | M | TC-FIND-004 |
| FR-SEARCH-01 | 상호·별칭·출연자·채널·프로그램·지역 이름으로 검색한다(`/search?q=`) | M | TC-DATA-022, TC-DATA-023, TC-DATA-026, TC-SEARCH-001, TC-SEARCH-003 |
| FR-SEARCH-02 | 한글 초성으로 검색한다 | S | TC-DATA-022, TC-DATA-023, TC-DATA-024, TC-SEARCH-002 |
| FR-SEARCH-03 | 결과가 0건이면 제보를 권한다 | M | TC-SEARCH-006 |
| FR-SAVE-01 | 로그인 없이 가게를 "가 볼 곳"·"다녀옴"으로 기기에 저장한다 | M | TC-SAVE-001, TC-SAVE-002 |
| FR-SAVE-02 | 기기에 저장한 가게 목록을 본다 | M | TC-SAVE-003 |
| FR-SHARE-01 | 가게·영상·출연자 페이지를 카카오톡 공유와 Web Share로 나눈다 | M | TC-SHARE-001, TC-SHARE-002 |
| FR-SHARE-02 | 공유 미리보기 이미지를 가게 이름과 다녀간 유튜버 수로 직접 만든다 | M | TC-SHARE-003 |
| FR-SHARE-03 | 공유 링크로 들어온 방문을 "공유"로 센다 | M | TC-SHARE-004 |
| FR-INQ-01 | 로그인 없이 제보·문의를 받는다 | M | TC-INQ-001, TC-INQ-002, TC-INQ-003 |
| FR-INQ-02 | 회신 이메일은 선택 입력이고, 받을 때 수집·이용 고지와 동의를 받는다 | M | TC-INQ-010, TC-INQ-011 |
| FR-INQ-03 | 자동 등록을 겹겹으로 막는다 | M | TC-INQ-004, TC-INQ-005, TC-INQ-006, TC-INQ-007, TC-INQ-009 |
| FR-INQ-04 | 접수하면 화면에 접수 번호와 목표 처리 기한을 보이고, 이메일이 있으면 처리 결과를 메일로 회신한다 | M | TC-ADMIN-035, TC-INQ-008, TC-INQ-012 |
| FR-INQ-05 | 개인정보 요청(열람·정정·삭제·처리정지)을 받는다 | M | TC-DATA-060, TC-INQ-013 |
| FR-INQ-06 | 가게 페이지에서 연 문의는 그 가게와 연결되고 요청자 종류(일반·가게 관계자)를 고른다 | M | TC-INQ-014, TC-PLACE-013 |
| FR-ADMIN-01 | 관리자 화면 공통 규칙을 지킨다 | M | TC-ADMIN-019 |
| FR-ADMIN-02 | 여러 줄을 한 번에 처리한다(공개·제외·숨김·되살리기) | S | TC-ADMIN-014 |
| FR-ADMIN-03 | 동시 수정을 막는다 | M | TC-ADMIN-005 |
| FR-ADMIN-04 | 입력 대기열에 콘텐츠 링크를 모은다 | M | TC-ADMIN-003 |
| FR-ADMIN-05 | 대기열에서 연 링크에 "입력 중" 표시를 붙인다 | M | TC-ADMIN-004 |
| FR-ADMIN-06 | 근거 등록 1단계: 링크를 붙여 넣으면 플랫폼·영상 번호를 알아내고, 이미 있으면 그 콘텐츠를 연다 | M | TC-ADMIN-001, TC-ADMIN-002 |
| FR-ADMIN-07 | 근거 등록 2단계: 오른쪽 플레이어를 보며 제목·채널·게시일을 사람이 확정한다 | M | TC-ADMIN-020 |
| FR-ADMIN-08 | 근거 등록 3단계: 출연자와 광고 표시를 넣는다 | M | TC-ADMIN-021 |
| FR-ADMIN-09 | 근거 등록 4단계: 우리 가게와 인허가 식당을 함께 검색해 연결하고, 어디에도 없으면 그 자리에서 직접 등록한다 | M | TC-DATA-026, TC-ADMIN-006, TC-ADMIN-007, TC-ADMIN-008 |
| FR-ADMIN-10 | 근거 등록 5단계: "지금 장면" 버튼으로 재생 시각을 넣고 메뉴를 선택 입력한다 | M | TC-ADMIN-009 |
| FR-ADMIN-11 | 근거 등록 6단계: 체크리스트를 거쳐 근거마다 공개하거나, 사유를 골라 그 가게만 제외한다 | M | TC-DATA-040, TC-DATA-041, TC-DATA-042, TC-ADMIN-010, TC-ADMIN-011 |
| FR-ADMIN-12 | 직전 입력값(채널·프로그램·출연자)을 기억하고 단축키를 둔다 | S | TC-ADMIN-022 |
| FR-ADMIN-13 | 엑셀 일괄 등록으로 초기 대량 입력을 한다 | S | TC-ADMIN-023 |
| FR-ADMIN-14 | 근거 연결을 해제한다 | M | TC-DATA-043 |
| FR-ADMIN-15 | 가게 정보를 고친다(상호·별칭·주소·좌표·영업시간·링크·메뉴·업주 변경일) | M | TC-DATA-024, TC-DATA-035, TC-PLACE-009 |
| FR-ADMIN-16 | 출연자·채널·프로그램을 관리한다 | M | TC-ADMIN-024 |
| FR-ADMIN-17 | 인허가 연결 후보를 확인해 연결하거나 거절한다 | M | TC-ADMIN-025 |
| FR-ADMIN-18 | 폐업 후보와 다시 확인할 가게 목록을 본다 | M | TC-ADMIN-026 |
| FR-ADMIN-19 | 가게 영업 상태를 확인해 기록한다 | M | TC-DATA-046, TC-DATA-048 |
| FR-ADMIN-20 | 문의·제보를 처리한다 | M | TC-ADMIN-027 |
| FR-ADMIN-21 | 개인정보 요청을 따로 모아 본다 | M | TC-DATA-060, TC-ADMIN-018 |
| FR-ADMIN-22 | 노출 조치를 4단계로 건다 | M | TC-DATA-039, TC-ADMIN-017 |
| FR-ADMIN-23 | 대시보드에 오늘 할 일, 차별점 기준 4개, 성공 지표를 보인다 | M | TC-ADMIN-028 |
| FR-ADMIN-24 | 검색어 분석: 기간별 상위 검색어와 결과 0건 검색어를 보인다 | S | TC-SEARCH-004, TC-PRIV-004 |
| FR-ADMIN-25 | 활동 기록을 운영자·기간·행동·대상·정보주체로 거른다 | M | TC-ADMIN-013 |
| FR-ADMIN-26 | 가게·근거·콘텐츠 상세의 이력 탭에서 변경을 보고 되돌린다 | S | TC-ADMIN-015 |
| FR-ADMIN-27 | 메일 발송 기록을 보고 실패한 메일을 다시 보낸다 | M | TC-PRIV-003 |
| FR-ADMIN-28 | 정기 작업 결과를 보고 실패한 작업을 다시 실행한다 | M | TC-OPS-020 |
| FR-ADMIN-29 | 시스템 상태를 본다 | S | TC-ADMIN-029 |
| FR-ADMIN-30 | 운영 설정과 점검 모드를 바꾼다 | M | TC-OPS-019 |
| FR-ADMIN-31 | 약관·처리방침·공지를 판으로 게시한다 | M | TC-ADMIN-030 |
| FR-ADMIN-32 | 메일 템플릿을 종류·언어·판별로 고친다 | S | TC-DATA-062 |
| FR-ADMIN-33 | 공통 코드와 언어별 이름을 관리한다 | M | TC-ADMIN-031 |
| FR-ADMIN-34 | 금지어(화면 금지 표현, 스팸 단어)를 넣고 뺀다 | M | TC-DATA-061, TC-ADMIN-012, TC-PAGE-005 |
| FR-ADMIN-35 | 운영자를 등록·해제하고 역할에 권한을 연결한다 | M | TC-DATA-044, TC-DATA-045, TC-DATA-057, TC-DATA-058, TC-DATA-059, TC-DATA-063, TC-AUTH-008, TC-AUTH-010, TC-AUTH-020, TC-AUTH-021, TC-AUTH-023, TC-ADMIN-034 |
| FR-ADMIN-36 | 휴지통에서 삭제 표시한 가게·콘텐츠·출연자와 해제한 근거를 되살린다 | S | TC-ADMIN-016 |
| FR-ADMIN-37 | 주 1회 근거 링크를 점검해 삭제·비공개된 영상을 알린다 | M | TC-ADMIN-032 |
| FR-ADMIN-38 | 권리자 요청은 두 운영자에게 바로, 나머지 문의는 매일 요약 메일로 알린다 | M | TC-ADMIN-033 |
| FR-AUTH-01 | 운영자는 `/admin/login`에서 카카오·Google로 로그인한다 | M | TC-DATA-053, TC-DATA-054, TC-DATA-055, TC-DATA-056, TC-AUTH-001, TC-AUTH-002, TC-AUTH-012, TC-AUTH-022, TC-AUTH-024 |
| FR-AUTH-02 | 운영 API는 소셜 로그인과 패스키 두 요소를 모두 거친 세션만 받는다 | M | TC-AUTH-003, TC-AUTH-004, TC-AUTH-011, TC-AUTH-018, TC-AUTH-019, TC-AUTH-022 |
| FR-AUTH-03 | 세션은 서버에 두고 쿠키는 `__session`(HttpOnly·Secure·SameSite=Lax)이다 | M | TC-AUTH-005, TC-AUTH-006, TC-AUTH-007 |
| FR-AUTH-04 | 역할·권한은 요청마다 DB에서 확인한다 | M | TC-AUTH-008, TC-AUTH-009 |
| FR-AUTH-05 | 첫 소유자 계정을 저장소에 개인 식별 값을 남기지 않고 만들고, 같은 방법으로 소유자의 패스키를 초기화할 수 있다 | M | TC-AUTH-015, TC-AUTH-017 |
| FR-AUTH-06 | 로그아웃하면 서버 세션을 지운다 | M | TC-AUTH-016 |
| FR-DATA-01 | 인허가(일반음식점·휴게음식점·제과점) 전체를 폐업 포함으로 한 번에 적재한다 | M | TC-DATA-064 |
| FR-DATA-02 | 인허가를 매일 동기화한다 | M | TC-DATA-025, TC-DATA-065 |
| FR-DATA-03 | 우리 가게의 인허가 영업 상태가 바뀌면 상태 이력과 폐업 후보를 만든다 | M | TC-DATA-046, TC-DATA-047, TC-DATA-066 |
| FR-DATA-04 | 직접 등록 가게와 상호·주소가 같은 새 인허가 항목을 연결 후보로 만든다 | M | TC-DATA-067 |
| FR-DATA-05 | 가게 데이터는 해외를 막지 않는 형식으로 저장한다 | M | TC-DATA-038, TC-DATA-050, TC-DATA-051, TC-DATA-052 |
| FR-DATA-06 | 외부 지도 회사의 데이터는 링크와 장소 ID만 저장한다 | M | TC-DATA-068 |
| FR-DATA-07 | 행동 로그를 14개월 보관한 뒤 지우고, 지우기 전에 월별 집계를 남긴다 | M | TC-DATA-069 |
| FR-SEO-01 | 대표 주소는 `https://www.matfollow.com` 하나다 | M | TC-SEO-002 |
| FR-SEO-02 | 공개 페이지 주소는 `/종류/짧은번호/한글이름`이다 | M | TC-DATA-037, TC-SEC-004, TC-SEO-001 |
| FR-SEO-03 | 검색 노출 기준을 채운 가게만 검색엔진에 내보낸다 | M | TC-SEO-003, TC-SEO-005 |
| FR-SEO-04 | sitemap은 공개되고 노출 기준을 채운 가게·영상·출연자·지역 페이지만 담는다 | M | TC-SEO-004 |
| FR-SEO-05 | 구조화 데이터를 넣는다 | M | TC-SEO-006 |
| FR-SEO-06 | 검색 결과·영상 링크 찾기·공유 리스트·회원·관리자 주소는 검색에서 뺀다 | M | TC-SEARCH-005, TC-SEO-009 |
| FR-SEO-07 | Google Search Console과 네이버 서치어드바이저에 사이트를 등록하고 sitemap을 제출한다 | S | TC-SEO-010 |
| FR-EVT-01 | 성공 지표에 필요한 행동을 기록한다 | M | TC-SEARCH-004, TC-EVT-003 |
| FR-EVT-02 | 들어온 길을 기록한다 | M | TC-EVT-003 |
| FR-EVT-03 | 익명 ID로 방문자를 센다 | M | TC-EVT-005 |
| FR-EVT-04 | 행동을 모아 한 번에 보낸다 | M | TC-EVT-001, TC-EVT-002, TC-EVT-004 |
| FR-EVT-05 | 실제 사용자 웹 성능(Core Web Vitals)을 기록한다 | S | TC-EVT-006 |
| FR-EVT-06 | 화면 오류를 우리 API로 모은다 | S | TC-EVT-007 |
| NFR-A11Y-01 | WCAG 2.2 AA와 한국형 웹 콘텐츠 접근성 지침 2.2를 따른다 | M | TC-A11Y-002, TC-A11Y-003 |
| NFR-A11Y-02 | 지도 없이 목록만으로 가게 찾기부터 길찾기까지 끝낼 수 있다 | M | TC-A11Y-001 |
| NFR-A11Y-03 | 글자 대비 AA, 포커스 표시 유지, 아이콘 버튼 이름, 누르는 곳 44x44px, 동작 줄이기 설정 존중 | M | TC-A11Y-001 |
| NFR-COMPAT-01 | 휴대폰 iOS Safari·Android Chrome, 데스크톱 Chrome·Edge·Safari·Firefox의 최신 두 판에서 핵심 흐름이 된다 | M | TC-COMPAT-001, TC-COMPAT-002 |
| NFR-COMPAT-02 | 카카오톡·네이버 앱 안의 브라우저에서 가게 페이지·길찾기·공유가 된다 | S | TC-COMPAT-003 |
| NFR-COMPAT-03 | 화면 폭 360px부터 깨지지 않는다 | M | TC-COMPAT-004 |
| NFR-PERF-01 | 응답 시간 p95: 일반 API 300ms 이하, 지도 핀 500ms 이하 | M | TC-PERF-001 |
| NFR-PERF-02 | Core Web Vitals: LCP 2.5초, INP 200ms, CLS 0.1 이하(휴대폰·데스크톱 각 75번째 백분위수) | M | TC-PERF-002 |
| NFR-PERF-03 | 공개 페이지는 CDN 캐시(`Cache-Control: public, s-maxage=300`)를 쓰고, 근거를 공개하면 늦어도 5분 안에 반영된다 | M | TC-INQ-002, TC-SEO-007, TC-SEO-008 |
| NFR-PERF-04 | DB 연결 수 한도: ECS 최대 작업 수 × Hikari 풀 + 정기 작업 + 여유 20%가 DB 최대 연결 수를 넘지 않는다 | M | TC-PERF-003 |
| NFR-PERF-05 | 모든 외부 HTTP 호출에 연결 2초·응답 5초 시간 제한을 명시한다 | M | TC-OPS-004, TC-OPS-005, TC-OPS-006, TC-OPS-007, TC-PERF-004 |
| NFR-PERF-06 | 오픈부터 수만 명까지 구성 변경 없이 버틴다 | S | TC-PERF-005 |
| NFR-PERF-07 | 행동 로그가 1천만 행을 넘거나 삭제가 느려지면 월별 파티션으로 바꾼다 | S | TC-PERF-006 |
| NFR-OPS-01 | 공개 API 월 가용성 99.5% 이상, 5xx 비율 1% 미만 | M | TC-OPS-025 |
| NFR-OPS-02 | 정기 작업(인허가 적재, 백업, 링크 점검)은 실패하면 그날 안에 다시 성공시킨다 | M | TC-OPS-020 |
| NFR-OPS-03 | 데이터 손실은 몇 분 이내(시점 복구), 복구는 4시간 이내 | M | TC-OPS-022 |
| NFR-OPS-04 | 무중단 배포와 이전 리비전으로 즉시 되돌리기 | M | TC-OPS-015, TC-OPS-021 |
| NFR-OPS-05 | 알림: 가용성 검사 연속 실패, 5xx 2%(5분), p95가 목표의 2배(10분), 정기 작업 실패, DB 디스크·연결 80%, 예산 50·90·100% | M | TC-OPS-023 |
| NFR-OPS-06 | 구조화 로그와 요청 추적: 같은 추적 번호가 로그와 오류 응답(`traceId`)에 들어간다 | M | TC-OPS-008, TC-OPS-009, TC-OPS-010, TC-OPS-011, TC-OPS-012, TC-OPS-013, TC-OPS-014, TC-OPS-015, TC-SEC-001 |
| NFR-OPS-07 | 모든 PR은 형식·린트·타입·시험·OpenAPI 비교·비밀 값 검사를 통과해야 합친다 | M | TC-OPS-017 |
| NFR-OPS-08 | 운영 문서: 되돌리기·점검 모드·백업 복구·작업 다시 돌리기·유출 대응 안내서, 장애 사후 기록 | M | TC-OPS-026 |
| NFR-OPS-09 | 화면 문구는 한 곳에 모아 두고, 해외를 시작할 때 다국어 모듈을 넣는다 | S | TC-OPS-027 |
| NFR-SEC-01 | OWASP ASVS 5.0.0 레벨 2와 ISMS-P 보호대책을 합친 점검표를 오픈 전에 항목별로 확인한다 | M | TC-SEC-013 |
| NFR-SEC-02 | 기본은 거부하고 공개 API만 명시해서 연다. 신원·역할·소유권은 서버가 DB로 확인하고 요청 본문의 회원 번호를 믿지 않는다 | M | TC-SEC-005, TC-AUTH-014 |
| NFR-SEC-03 | 모든 API를 역할별 사용자로 불러 기대한 상태 코드가 나오는지 표 하나로 시험한다 | M | TC-AUTH-013, TC-AUTH-014 |
| NFR-SEC-04 | CSRF 보호: 세션 저장 토큰 + `X-XSRF-TOKEN` 헤더. 세션 없는 쓰기는 Origin·Sec-Fetch-Site로 같은 출처를 확인한다 | M | TC-SEC-006, TC-SEC-007 |
| NFR-SEC-05 | 보안 헤더: HSTS, CSP(운영 확인 뒤 차단 모드), nosniff, frame-ancestors 'none', Referrer-Policy. CORS는 열지 않는다 | M | TC-SEC-008, TC-SEC-009 |
| NFR-SEC-06 | 사용자 글은 일반 텍스트로만 저장·표시하고 `v-html`은 린트로 막는다 | M | TC-SEC-010, TC-SEC-011 |
| NFR-SEC-07 | 비밀 값은 Secrets Manager에만 두고, 배포는 액세스 키 없이 GitHub OIDC로 IAM 역할을 받아 한다. 커밋의 비밀 값을 CI에서 검사한다 | M | TC-SEC-012 |
| NFR-SEC-08 | DB는 사설 IP만, API는 실행 역할(필요한 표 권한만)로 붙고 마이그레이션은 별도 역할로 돌린다 | M | TC-DATA-015, TC-DATA-027, TC-DATA-028, TC-DATA-029, TC-DATA-030, TC-DATA-031, TC-DATA-032, TC-DATA-033, TC-OPS-024 |
| NFR-SEC-09 | 클라우드 최소 권한: 용도별 IAM 역할(실행·작업·배포·스케줄러·Terraform), 액세스 키 없음, 사람 계정 MFA 필수 | M | TC-SEC-014 |
| NFR-SEC-10 | 공급망: 외부 액션은 커밋 SHA로 고정, 워크플로 기본 권한 읽기 전용, 빌드마다 SBOM | M | TC-SEC-015 |
| NFR-SEC-11 | 취약점 신고 창구 `/.well-known/security.txt`(RFC 9116)를 연다 | S | TC-SEC-016 |
| NFR-SEC-12 | 오류 응답에 예외 이름·SQL·내부 번호를 넣지 않는다 | M | TC-SEC-001, TC-SEC-003 |
| NFR-SEC-13 | 비정상 대량 요청 때 앞단(CloudFront)에 AWS WAF를 코드 변경 없이 붙일 수 있게 IP 함수·캐시 헤더를 앞단 규칙에 맞춰 둔다 | S | TC-OPS-024, TC-SEC-017 |
| NFR-PRIV-01 | 사용자 위치·IP는 서버에 보내거나 저장하지 않는다(운영자 접속 IP는 접속기록에만) | M | TC-MAP-002, TC-PRIV-002 |
| NFR-PRIV-02 | 로그에 토큰·이메일·위치·요청 본문을 남기지 않는다 | M | TC-PRIV-001 |
| NFR-PRIV-03 | 관리자 접속기록에 식별자·일시·접속지·처리한 정보주체·수행 업무를 남기고, 쌓기만 하며 고치지 못한다. 보관 기간(3년)이 지난 행만 지울 수 있다 | M | TC-DATA-010, TC-DATA-011, TC-DATA-031, TC-DATA-049, TC-DATA-070, TC-DATA-071, TC-DATA-072, TC-ADMIN-013, TC-PRIV-005 |
| NFR-PRIV-04 | 보관 기간과 파기는 POL-PRIV-04의 표를 따르고, 기한이 지난 값은 정기 작업이 지운다 | M | TC-INQ-010, TC-PRIV-006 |
| NFR-PRIV-05 | 개인정보 유출을 알게 된 때부터 72시간 안에 정보주체에게 알린다 | M | TC-PRIV-007 |
| NFR-PRIV-06 | 고유식별정보·카드·계좌·생체정보는 받지 않는다. 사업자등록증 사진은 확인 즉시 지운다 | M | TC-PRIV-008 |

## 6. 테스트 케이스

### 6.1 DATA: 데이터 모델, DB 규칙, 인허가 적재

공통 사전 조건: Testcontainers가 띄운 `postgis/postgis:18-3.6`에 Flyway 마이그레이션 전부를 적용한 DB. 시험마다 트랜잭션을 되돌려 서로 영향을 주지 않는다(`DbTestSupport`). 수준은 모두 DB 통합, 상태는 모두 `자동`이다. 시험 클래스는 `api/src/test/java/com/matfollow/` 아래에 있다.

근거 결정: [0003](../decisions/0003-database-and-data-access.md), [0008](../decisions/0008-database-roles-and-local-db.md), [0010](../decisions/0010-phase1-schema-migration.md).

**실행 환경과 버전**

| 번호 | 요구사항 | 시험 조건 | 입력값 | 예상 결과 | 자동 시험 |
| --- | --- | --- | --- | --- | --- |
| TC-DATA-001 | SRS 3.6 | 앱이 시험 DB와 함께 뜬다 | 스프링 컨텍스트 시작 | 오류 없이 뜸 | `MatfollowApiApplicationTests#contextLoads` |
| TC-DATA-002 | SRS 3.6 | MyBatis가 PostgreSQL 18에 붙는다 | `server_version_num` 조회 | 180000 이상 189999 이하 | `MatfollowApiApplicationTests#myBatisReachesPostgresql18` |
| TC-DATA-003 | SRS 3.6 | PostGIS 3.6이 있다 | 사용 가능한 PostGIS 버전 조회 | `3.6.`으로 시작 | `MatfollowApiApplicationTests#postgis36IsAvailable` |

**기본 마이그레이션(스키마·확장·공통 함수)**

| 번호 | 요구사항 | 시험 조건 | 입력값 | 예상 결과 | 자동 시험 |
| --- | --- | --- | --- | --- | --- |
| TC-DATA-004 | SRS 3.5 | `app` 스키마가 있다 | `pg_namespace` 조회 | 1개 | `BaseMigrationTests#appSchemaExists` |
| TC-DATA-005 | SRS 3.5 | Flyway 기록 표가 `app`에 있다 | `to_regclass('app.flyway_schema_history')` | 표 이름이 나옴 | `BaseMigrationTests#flywayHistoryLivesInAppSchema` |
| TC-DATA-006 | SRS 3.5 | PostGIS·pg_trgm이 설치된다 | `pg_extension` 조회 | 두 확장, PostGIS는 3.6.x | `BaseMigrationTests#postgisAndTrigramExtensionsAreInstalled` |
| TC-DATA-007 | SRS 3.5 | 초성 함수가 한글 음절을 초성으로 바꾼다 | `맛팔로우`, `까치산역 2번`, 빈 문자열 | `ㅁㅍㄹㅇ`, `ㄲㅊㅅㅇ 2ㅂ`, null | `BaseMigrationTests#hangulInitialsTurnsSyllablesIntoInitialConsonants` |
| TC-DATA-008 | SRS 3.5 | 초성 함수가 생성 열에 쓸 수 있는 IMMUTABLE이다 | `pg_proc.provolatile` | `i` | `BaseMigrationTests#hangulInitialsIsImmutableSoGeneratedColumnsCanUseIt` |
| TC-DATA-009 | SRS 3.5 | `set_updated_at` 트리거가 수정 시각을 갱신한다 | 임시 표 행 수정 | `updated_at = now()` | `BaseMigrationTests#setUpdatedAtRefreshesUpdatedAtOnUpdate` |
| TC-DATA-010 | NFR-PRIV-03 | `reject_change`가 수정을 막는다 | 쌓기 전용 임시 표 `update` | SQLSTATE 23001 | `BaseMigrationTests#rejectChangeBlocksUpdate` |
| TC-DATA-011 | NFR-PRIV-03 | `reject_change`가 삭제를 막는다 | 쌓기 전용 임시 표 `delete` | SQLSTATE 23001 | `BaseMigrationTests#rejectChangeBlocksDelete` |

**스키마 모양과 공통 규약**

| 번호 | 요구사항 | 시험 조건 | 입력값 | 예상 결과 | 자동 시험 |
| --- | --- | --- | --- | --- | --- |
| TC-DATA-012 | SRS 3.5 | Phase 1 앱 표가 정확히 35개다 | `app` 스키마 표 목록 | 35개 | `SchemaTests#phaseOneCreatesExactly35AppTables` |
| TC-DATA-013 | SRS 3.5 | Phase 2로 미룬 표 14개가 없다 | `reviews`, `follows`, `address_points`, `idempotency_keys`, `event_monthly_stats` 등 | 하나도 없음 | `SchemaTests#deferredPhaseTwoTablesAreNotCreated` |
| TC-DATA-014 | SRS 3.5 | 로그인 공식 표는 `auth` 스키마에 있다 | `auth` 표 목록 | `spring_session`, `spring_session_attributes`, `user_credentials`, `user_entities` | `SchemaTests#officialLoginTablesLiveInAuthSchema` |
| TC-DATA-015 | SRS 3.5, NFR-SEC-08 | `public`에는 PostGIS 표 말고 아무것도 없다 | `public` 표 목록 | PostGIS 표만 | `SchemaTests#nothingIsCreatedInPublicSchemaExceptPostgis` |
| TC-DATA-016 | SRS 3.5 | 모든 앱 표에 `created_at`이 있다 | 열 목록 | 35개 표 모두 | `SchemaTests#everyAppTableHasCreatedAt` |
| TC-DATA-017 | SRS 3.5 | 고칠 수 있는 표에는 `updated_at`과 그 트리거가 있다 | 쌓기 전용 3개를 뺀 표 | 열과 트리거 모두 있음 | `SchemaTests#everyMutableAppTableHasUpdatedAtAndItsTrigger` |
| TC-DATA-018 | SRS 3.5 | 실제 표에서 수정 시각이 갱신된다 | `places` 행 수정 | `updated_at = now()` | `SchemaTests#updatedAtTriggerRefreshesTimestamp` |
| TC-DATA-019 | SRS 3.5 | 내부 번호는 `generated always as identity`다 | `information_schema.columns` | 예외 없음 | `SchemaTests#internalIdsAreGeneratedAlwaysByIdentity` |
| TC-DATA-020 | SRS 3.5 | 좌표는 WGS84 Point다 | `geography_columns` | `license_places`, `places` 모두 `Point:4326` | `SchemaTests#coordinatesArePointsInWgs84` |
| TC-DATA-021 | SRS 3.5 | 모든 제약 이름이 `표_열_종류` 규칙을 따른다 | `pg_constraint` | 어긋나는 이름 없음 | `SchemaTests#everyConstraintHasAConventionalName` |

**이름 검색 열**

| 번호 | 요구사항 | 시험 조건 | 입력값 | 예상 결과 | 자동 시험 |
| --- | --- | --- | --- | --- | --- |
| TC-DATA-022 | FR-SEARCH-01, FR-SEARCH-02 | `search_key`는 공백·기호를 빼고 소문자로 만든다 | `을지로 집`, `(주)맛집 & Bar!` | `을지로집`, `주맛집bar` | `SearchKeyTests#searchKeyDropsSpacesAndPunctuationAndLowercases` |
| TC-DATA-023 | FR-SEARCH-01, FR-SEARCH-02 | 가게 이름을 넣으면 검색·초성 열이 채워진다 | `을지로 집 2호점` | `을지로집2호점`, `ㅇㅈㄹㅈ2ㅎㅈ` | `SearchKeyTests#placeNameFillsSearchAndInitialsKeys` |
| TC-DATA-024 | FR-SEARCH-02, FR-ADMIN-15 | 이름을 바꾸면 두 열이 다시 계산된다 | `name` 수정 | 새 초성 | `SearchKeyTests#renamingAPlaceRecomputesKeys` |
| TC-DATA-025 | FR-DATA-02 | 인허가 표에는 `search_key`만 있고 초성 열은 없다 | `license_places` | 초성 열 0개(동기화 비용 절감) | `SearchKeyTests#licensePlacesHaveSearchKeyButNoInitialsKey` |
| TC-DATA-026 | FR-SEARCH-01, FR-ADMIN-09 | trigram 인덱스로 부분 이름을 찾는다 | `지로` | `을지로` 가게가 찾아짐, 인덱스 5개 존재 | `SearchKeyTests#trigramIndexesFindPartialNames` |

**DB 역할과 권한**

사전 조건: 실행 역할 `matfollow_app`으로 따로 연결한다.

| 번호 | 요구사항 | 시험 조건 | 입력값 | 예상 결과 | 자동 시험 |
| --- | --- | --- | --- | --- | --- |
| TC-DATA-027 | NFR-SEC-08 | 실행 역할이 `app` 스키마를 쓸 수 있다 | `app` 표 조회 | 성공 | `AppRolePrivilegeTests#appRoleCanUseAppSchema` |
| TC-DATA-028 | NFR-SEC-08 | 실행 역할은 `app`에 표를 만들 수 없다 | `create table app.x` | 권한 오류 | `AppRolePrivilegeTests#appRoleCannotCreateTablesInAppSchema` |
| TC-DATA-029 | NFR-SEC-08 | 실행 역할은 `public`에 표를 만들 수 없다 | `create table public.x` | 권한 오류 | `AppRolePrivilegeTests#appRoleCannotCreateTablesInPublicSchema` |
| TC-DATA-030 | NFR-SEC-08 | 실행 역할이 identity 열을 포함해 행을 넣는다 | `places`, `place_status_events` 넣기 | 성공 | `AppRolePrivilegeTests#appRoleCanWriteRowsIncludingIdentityColumns` |
| TC-DATA-031 | NFR-SEC-08, NFR-PRIV-03 | 실행 역할은 쌓기 전용 표를 고칠 수 없다 | `admin_audit_logs` 수정 | 권한 오류 | `AppRolePrivilegeTests#appRoleCannotUpdateAppendOnlyTables` |
| TC-DATA-032 | NFR-SEC-08 | 실행 역할은 마이그레이션 기록을 읽을 수 없다 | `flyway_schema_history` 조회 | 권한 오류 | `AppRolePrivilegeTests#appRoleCannotReadMigrationHistory` |
| TC-DATA-033 | NFR-SEC-08 | 모든 앱 표에 실행 역할 권한이 있다 | 표 35개 | 빠진 표 없음 | `AppRolePrivilegeTests#appRoleHasPrivilegesOnEveryAppTable` |

**잘못된 값(ERD `smoke-values.sql`에서 옮김)**

| 번호 | 요구사항 | 시험 조건 | 입력값(경계) | 예상 결과 | 자동 시험 |
| --- | --- | --- | --- | --- | --- |
| TC-DATA-034 | FR-PLACE-05 | 요일은 ISO 8601 1~7 | 0(밖) | `place_hours_weekday_check` | `SmokeValueTests#weekdayMustBeIsoOneToSeven` |
| TC-DATA-035 | FR-PLACE-05, FR-ADMIN-15 | 자정을 넘는 영업은 `closes_next_day`가 필요하다 | 18:00~02:00 표시 있음 / 11:00~02:00 표시 없음 | 있으면 저장, 없으면 `place_hours_time_check` | `SmokeValueTests#overnightHoursNeedClosesNextDay` |
| TC-DATA-036 | SRS 3.5 | 탈퇴 상태는 탈퇴 시각이 필요하다 | `status='withdrawn'`, 시각 없음 | `users_withdrawn_check` | `SmokeValueTests#withdrawnUserNeedsWithdrawnAt` |
| TC-DATA-037 | FR-SEO-02 | 주소 번호는 소문자·숫자 10자 | `BAD` | `users_public_id_check` | `SmokeValueTests#publicIdIsTenLowercaseLettersOrDigits` |
| TC-DATA-038 | FR-DATA-05 | 나라 코드는 ISO 대문자 두 자 | `kr` | `places_country_code_check` | `SmokeValueTests#countryCodeIsUppercaseIso` |
| TC-DATA-039 | FR-ADMIN-22 | 기간 없는 숨김은 예외 사유가 필요하다 | 기간 있는 숨김 / 기간 없고 사유 없음 | 앞은 저장, 뒤는 `place_restrictions_hidden_reason_check` | `SmokeValueTests#indefiniteHidingNeedsAnExceptionReason` |

**동작 규칙(ERD `smoke-behaviors.sql` 1~20번에서 옮김)**

| 번호 | 요구사항 | 원본 | 시험 조건 | 입력값 | 예상 결과 | 자동 시험 |
| --- | --- | --- | --- | --- | --- | --- |
| TC-DATA-040 | FR-ADMIN-11 | 1 | 한 영상의 가게를 근거 단위로 따로 공개한다 | 같은 영상에 `published` 1건, `skipped` 1건 | 둘 다 저장 | `SmokeBehaviorTests#visitsArePublishedOneByOne` |
| TC-DATA-041 | FR-ADMIN-11 | 2 | 공개 근거는 공개 시각이 필요하다 | `published`, `published_at` 없음 | `visits_published_check` | `SmokeBehaviorTests#publishedVisitNeedsPublishedAt` |
| TC-DATA-042 | FR-ADMIN-11 | 3 | 같은 가게·영상의 활성 근거는 하나 | 같은 쌍 두 번 | 부분 고유 인덱스 위반 | `SmokeBehaviorTests#onlyOneActiveVisitPerPlaceAndMedia` |
| TC-DATA-043 | FR-ADMIN-14 | 4 | 연결 해제는 행을 남기고 다시 연결할 수 있다 | `unlinked` 뒤 같은 쌍 다시 공개 | 두 행 | `SmokeBehaviorTests#unlinkedVisitKeepsItsRowAndAllowsRelinking` |
| TC-DATA-044 | FR-ADMIN-35 | 5 | 관리자 해제·재지정 이력이 남는다 | 해제 뒤 재지정 | 2행 | `SmokeBehaviorTests#adminRevokeAndRegrantKeepsHistory` |
| TC-DATA-045 | FR-ADMIN-35 | 6 | 활성 관리자 지정은 한 사람에 하나 | 동시에 두 지정 | 부분 고유 인덱스 위반 | `SmokeBehaviorTests#onlyOneActiveAdminGrantPerUser` |
| TC-DATA-046 | FR-ADMIN-19, FR-DATA-03 | 7 | 상태 이력이 가게 상태를 정한다 | 폐업 이력 넣기 | `places.status='closed'`, 출처·폐업일 반영 | `SmokeBehaviorTests#statusHistoryDrivesPlaceStatus` |
| TC-DATA-047 | FR-DATA-03 | 7(덧붙임) | 늦게 들어온 옛날 이력은 현재 상태를 바꾸지 않는다 | 새 이력 뒤 옛 날짜 이력 | 새 이력 상태 유지 | `SmokeBehaviorTests#olderStatusEventDoesNotOverrideNewerOne` |
| TC-DATA-048 | FR-ADMIN-19 | 8 | 상태 이력은 고칠 수 없다 | `place_status_events` 수정 | SQLSTATE 23001 | `SmokeBehaviorTests#statusHistoryIsAppendOnly` |
| TC-DATA-049 | NFR-PRIV-03 | 8(덧붙임) | 관리자 활동 기록은 고칠 수 없다 | `admin_audit_logs` 수정 | SQLSTATE 23001 | `SmokeBehaviorTests#adminAuditLogsAreAppendOnly` |
| TC-DATA-050 | FR-DATA-05 | 9 | 이름은 NFC만 받는다 | 자모가 풀린(NFD) 상호 | `places_name_check` | `SmokeBehaviorTests#namesMustBeNfcNormalized` |
| TC-DATA-051 | FR-DATA-05 | 10 | 시·군·구 코드는 숫자 다섯 자리 | `11-140` | `places_sigungu_code_check` | `SmokeBehaviorTests#sigunguCodeIsFiveDigits` |
| TC-DATA-052 | FR-DATA-05 | 11 | 바른 값은 통과한다 | 요일 7(일), NFC 이름, 다섯 자리 코드 | 저장 | `SmokeBehaviorTests#isoSundayNfcNameAndSigunguAreAccepted` |
| TC-DATA-053 | FR-AUTH-01 | 12 | 회원 번호는 우리가 만들고 소셜 계정을 잇는다 | `users` 넣기 뒤 `kakao` 연결 | uuid 생성, 연결 저장 | `SmokeBehaviorTests#userIdIsGeneratedByUsAndIdentityIsLinked` |
| TC-DATA-054 | FR-AUTH-01 | 13 | 같은 소셜 계정을 두 번 연결할 수 없다 | 같은 (공급자, 번호) 두 번 | 고유 위반 | `SmokeBehaviorTests#sameSocialAccountCannotBeLinkedTwice` |
| TC-DATA-055 | FR-AUTH-01 | 13(덧붙임) | 연결을 끊으면 같은 계정을 다시 연결한다 | 삭제 표시 뒤 다시 연결 | 저장 | `SmokeBehaviorTests#deletedIdentityCanBeRelinked` |
| TC-DATA-056 | FR-AUTH-01 | 14 | 없는 로그인 종류는 거부한다 | `facebook` | `user_identities_provider_check` | `SmokeBehaviorTests#unknownProviderIsRejected` |
| TC-DATA-057 | FR-ADMIN-35 | 15 | 권한 이름은 `자원.동작`이다 | `place.publish` | 저장 | `SmokeBehaviorTests#rolePermissionsUseResourceDotAction` |
| TC-DATA-058 | FR-ADMIN-35 | 16 | 형식이 틀린 권한 이름은 거부한다 | `PlacePublish` | `role_permissions_permission_check` | `SmokeBehaviorTests#badPermissionNameIsRejected` |
| TC-DATA-059 | FR-ADMIN-35 | 17 | 관리자는 있는 역할만 받는다 | 없는 역할 `editor` | `admins_role_code_fkey` | `SmokeBehaviorTests#adminNeedsAnExistingRole` |
| TC-DATA-060 | FR-INQ-05, FR-ADMIN-21 | 18 | 개인정보 요청은 처리 기한이 필요하다 | `privacy_kind` 있음, 기한 없음 | `inquiries_privacy_due_check` | `SmokeBehaviorTests#privacyRequestNeedsDueDate` |
| TC-DATA-061 | FR-ADMIN-34 | 19 | 활성 금지어는 중복될 수 없다 | 같은 종류·단어 두 번 | `blocked_terms_kind_term_key` | `SmokeBehaviorTests#activeBlockedTermIsUnique` |
| TC-DATA-062 | FR-ADMIN-32 | 20 | 메일 템플릿 판은 중복될 수 없다 | 같은 코드·판 두 번 | `message_templates_code_channel_lang_version_key` | `SmokeBehaviorTests#templateVersionIsUnique` |
| TC-DATA-063 | FR-ADMIN-35 | 기본 데이터 | 기본 역할이 들어 있다 | `roles where is_system` | `operator`, `owner` | `SmokeBehaviorTests#defaultRolesAreSeeded` |

**오픈 전 빈틈 고치기([0015](../decisions/0015-pre-launch-schema-gap-fixes.md))**

| 번호 | 요구사항 | 시험 조건 | 입력값 | 예상 결과 | 자동 시험 |
| --- | --- | --- | --- | --- | --- |
| TC-DATA-070 | NFR-PRIV-03, NFR-PRIV-04 | 3년이 지난 관리자 접속기록은 지울 수 있다 | `occurred_at`이 3년 + 1일 전인 행 삭제 | 1행 삭제 | `SchemaGapFixTests#auditLogsOlderThanThreeYearsCanBePurged` |
| TC-DATA-071 | NFR-PRIV-03 | 3년이 안 된 관리자 접속기록은 지울 수 없다 | 3년 - 1일 된 행 삭제 | SQLSTATE 23001 | `SchemaGapFixTests#auditLogsWithinThreeYearsCannotBeDeleted` |
| TC-DATA-072 | NFR-PRIV-03 | 3년이 지난 접속기록도 고칠 수 없다 | 3년 + 1일 된 행 수정 | SQLSTATE 23001 | `SchemaGapFixTests#oldAuditLogsStillCannotBeChanged` |
| TC-DATA-073 | FR-INQ-02 | 회신 이메일은 동의 시각이 필요하다 | `reply_email` 있음, `consented_at` 없음 | `inquiries_reply_email_consent_check` | `SchemaGapFixTests#replyEmailNeedsConsent` |
| TC-DATA-074 | FR-INQ-02 | 동의한 회신 이메일은 저장된다 | `reply_email`과 `consented_at` | 저장 | `SchemaGapFixTests#replyEmailWithConsentIsAccepted` |
| TC-DATA-075 | NFR-PRIV-04 | 처리 끝난 문의는 끝난 시각을 남긴다 | `done` + `closed_at` | 저장 | `SchemaGapFixTests#closedInquiryRecordsWhenItClosed` |
| TC-DATA-076 | NFR-PRIV-04 | 끝난 문의에 끝난 시각이 없으면 거부한다 | `rejected`, `closed_at` 없음 | `inquiries_closed_at_check` | `SchemaGapFixTests#closedInquiryWithoutClosedAtIsRejected` |
| TC-DATA-077 | NFR-PRIV-04 | 처리 중인 문의에는 끝난 시각이 없다 | `new` + `closed_at` | `inquiries_closed_at_check` | `SchemaGapFixTests#openInquiryCannotHaveClosedAt` |
| TC-DATA-078 | FR-PAGE-02 | 출연자 페이지는 기본 공개다 | `visibility` 없이 넣기 | `public` | `SchemaGapFixTests#peopleArePublicByDefault` |
| TC-DATA-079 | FR-PAGE-02 | 출연자 노출 상태는 정한 값만 받는다 | `secret` | `people_visibility_check` | `SchemaGapFixTests#peopleVisibilityIsOneOfTheKnownStates` |
| TC-DATA-080 | FR-ADMIN-22 | 지금 유효한 노출 조치를 인덱스로 찾는다 | `place_id`·`ends_at` 조건 실행 계획(순차 조회 끔) | `place_restrictions_place_id_ends_at_idx` 사용 | `SchemaGapFixTests#activeRestrictionLookupUsesAnIndex` |
| TC-DATA-081 | NFR-SEC-08 | 실행 역할이 새 열을 쓸 수 있다 | `inquiries.closed_at`, `people.visibility` 권한 | UPDATE 권한 있음 | `SchemaGapFixTests#appRoleCanReadTheNewColumns` |
| TC-DATA-082 | FR-PLACE-06, FR-DATA-07 | 표·열 설명이 설계·정책과 같다 | `event_logs`, `places.verified_at`, `mail_outbox.to_email` 설명 | 메모리 버퍼 문구 없음, 모든 가게의 마지막 확인일, 5일 | `SchemaGapFixTests#eventLogsCommentNoLongerDescribesServerMemoryBuffering` 외 2개 |

**공통 코드 처음 값과 운영 설정 형식([0016](../decisions/0016-common-code-seeds-and-setting-shapes.md))**

| 번호 | 요구사항 | 시험 조건 | 입력값 | 예상 결과 | 자동 시험 |
| --- | --- | --- | --- | --- | --- |
| TC-DATA-083 | FR-INQ-01, POL-INQ-02 | 문의 유형 처음 값이 정책 순서대로 있다 | `inquiry_type` 활성 코드 | 8개, 정책서 순서 | `SeedAndSettingShapeTests#inquiryTypesFollowThePolicyInOrder` |
| TC-DATA-084 | FR-ADMIN-22, POL-RESTRICT-03 | 노출 조치 사유 처음 값이 있다 | `restriction_reason` | 7개 | `SeedAndSettingShapeTests#restrictionReasonsFollowThePolicy` |
| TC-DATA-085 | FR-ADMIN-11, POL-CONT-02 | 제외 사유 처음 값이 있다 | `skip_reason` | 7개 | `SeedAndSettingShapeTests#skipReasonsFollowThePolicy` |
| TC-DATA-086 | FR-ADMIN-33 | 넣은 코드는 모두 한국어 이름이 있다 | `common_code_labels`의 `ko` | 빠진 코드 없음 | `SeedAndSettingShapeTests#everySeededCodeHasAKoreanLabel` |
| TC-DATA-087 | FR-ADMIN-33 | 공식 목록이 없는 묶음은 비어 있다 | `business_type`, `food_group`, `menu_size` | 코드 없음 | `SeedAndSettingShapeTests#groupsWithoutAnOfficialListAreNotSeeded` |
| TC-DATA-088 | SRS 3.6 | 운영 설정은 안전한 기본값으로 시작한다 | `maintenance`, `operator_alert_emails`, `holidays` | 점검 꺼짐, 빈 주소 목록, 빈 공휴일 | `SeedAndSettingShapeTests#settingsStartWithSafeDefaults` |
| TC-DATA-089 | SRS 3.6 | 정한 형식의 설정 값은 저장된다 | 점검 문구, 주소 2개, 2027년 공휴일 | 저장 | `SeedAndSettingShapeTests#validValuesAreAccepted` |
| TC-DATA-090 | SRS 3.6 | 정하지 않은 키는 검사하지 않는다 | `inquiry_hourly_limit` = 100 | 저장 | `SeedAndSettingShapeTests#otherKeysAreNotChecked` |
| TC-DATA-091 | SRS 3.6 | 점검 모드는 참·거짓 `enabled`가 필요하다 | `"on"` | `site_settings_value_check` | `SeedAndSettingShapeTests#maintenanceNeedsABooleanEnabled` |
| TC-DATA-092 | SRS 3.6 | 점검 안내 문구는 200자까지 | 201자 | `site_settings_value_check` | `SeedAndSettingShapeTests#maintenanceMessageIsAtMost200Characters` |
| TC-DATA-093 | SRS 3.6 | 알림 주소는 이메일 형식이다 | `not-an-address` | `site_settings_value_check` | `SeedAndSettingShapeTests#alertRecipientsMustLookLikeEmailAddresses` |
| TC-DATA-094 | SRS 3.6 | 알림 주소는 10개까지 | 11개 | `site_settings_value_check` | `SeedAndSettingShapeTests#alertRecipientsAreAtMostTen` |
| TC-DATA-095 | POL-OPS-05 | 공휴일 날짜는 그 연도에 속한다 | 2027년 아래 2028-01-01 | `site_settings_value_check` | `SeedAndSettingShapeTests#holidayDatesMustBelongToTheirYear` |
| TC-DATA-096 | POL-OPS-05 | 공휴일 날짜는 ISO 형식이다 | `2027-1-1` | `site_settings_value_check` | `SeedAndSettingShapeTests#holidaysNeedANameAndAnIsoDate` |
| TC-DATA-097 | POL-OPS-05 | 공휴일 날짜는 달력에 있어야 한다 | `2027-02-30` | `site_settings_value_check` | `SeedAndSettingShapeTests#holidayDatesMustExistOnTheCalendar` |
| TC-DATA-098 | NFR-SEC-08 | 실행 역할도 형식 검사를 거쳐 설정을 고친다 | 실행 역할로 알림 주소 수정, 틀린 점검 값 | 수정됨, 틀린 값은 `site_settings_value_check` | `AppRolePrivilegeTests#appRoleCanChangeSettingsThroughTheValueCheck` |

**인허가 적재·동기화(2단계)**

사전 조건: 공공데이터포털 응답은 WireMock 또는 견본 파일로 대신한다. 위 표와 달리 아직 기능이 없어 수준·우선·상태 칸을 둔다.

| 번호 | 요구사항 | 시험 조건 | 사전 조건 / 입력값 | 예상 결과 | 수준 | 우선 | 상태 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| TC-DATA-064 | FR-DATA-01 | 인허가 전체를 폐업 포함으로 적재한다 | 일반음식점·휴게음식점·제과점 견본 파일(영업·폐업 섞음) | 모두 적재, 좌표는 EPSG:5174에서 WGS84로 변환 | API 통합 | M | 예정 2단계 |
| TC-DATA-065 | FR-DATA-02 | 매일 동기화는 바뀐 행만 갱신한다 | `source_updated_at`이 바뀐 행 1개 | 그 행만 갱신, `sync_runs` 성공 기록 | API 통합 | M | 예정 2단계 |
| TC-DATA-066 | FR-DATA-03 | 우리 가게의 인허가가 폐업으로 바뀌면 상태 이력과 폐업 후보를 만든다 | 연결된 인허가 폐업 | `place_status_events` 1행, 폐업 후보 목록에 오름 | API 통합 | M | 예정 2단계 |
| TC-DATA-067 | FR-DATA-04 | 직접 등록 가게와 같은 새 인허가는 연결 후보만 만든다 | 상호·주소가 같은 새 항목 | `place_license_candidates` 1행, 가게는 자동으로 합치지 않음 | API 통합 | M | 예정 2단계 |
| TC-DATA-068 | FR-DATA-06 | 외부 지도 회사 데이터는 장소 ID와 링크만 저장한다 | 카카오·네이버 연결 저장 | 이름·주소·좌표를 저장하는 열이 없음 | 정적 검사 | M | 예정 3단계 |
| TC-DATA-069 | FR-DATA-07 | 14개월이 지난 행동 로그를 지운다 | 14개월 + 1일 된 행, 14개월 - 1일 된 행 | 앞 행만 삭제 | DB 통합 | M | 예정 4단계(월별 집계는 오픈 13개월째) |

앞으로 더할 DB 케이스(규칙): 새 제약·트리거를 만들면 막히는 경우와 통과하는 경우를 이 표에 한 줄씩 더하고, MyBatis 매퍼 쿼리마다 같은 컨테이너에서 실행하는 시험을 하나 이상 둔다([0003](../decisions/0003-database-and-data-access.md)).

### 6.2 OPS: API 공통 틀, 관측, 배포, 운영

| 번호 | 요구사항 | 시험 조건 | 사전 조건 / 입력값 | 예상 결과 | 수준 | 우선 | 자동 시험 / 상태 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| TC-OPS-001 | SRS 3.6 | 모듈 경계를 지킨다 | 전체 코드 | `ApplicationModules.verify()` 통과 | 모듈 경계 | M | `ModularityTests#modulesRespectBoundaries` · 자동 |
| TC-OPS-002 | SRS 3.6 | 계획한 모듈 네 개가 있다 | `shared`, `place`, `content`, `operation` | 네 모듈 | 모듈 경계 | M | `ModularityTests#appHasTheFourPlannedModules` · 자동 |
| TC-OPS-003 | SRS 3.6 | 다른 모듈 내부 접근을 잡아낸다 | 시험용 위반 예제 | 검증 실패 | 모듈 경계 | M | `ModularityTests#verifyRejectsAccessToAnotherModulesInternals` · 자동 |
| TC-OPS-004 | NFR-PERF-05 | 설정 기본값이 안전하다 | 값 없음 | 연결 2초·응답 5초 | 단위 | M | `MatfollowPropertiesTests#usesSafeDefaults` · 자동 |
| TC-OPS-005 | NFR-PERF-05 | 바른 설정값을 받는다 | 범위 안 값 | 바인딩 성공 | 단위 | M | `MatfollowPropertiesTests#acceptsValidValues` · 자동 |
| TC-OPS-006 | NFR-PERF-05 | 시간 제한 0은 시작을 막는다 | `0ms` | 검증 오류 | 단위 | M | `MatfollowPropertiesTests#rejectsZeroTimeout` · 자동 |
| TC-OPS-007 | NFR-PERF-05 | 시간 제한 30초 초과는 시작을 막는다 | `31s` | 검증 오류 | 단위 | M | `MatfollowPropertiesTests#rejectsTimeoutLongerThanThirtySeconds` · 자동 |
| TC-OPS-008 | NFR-OPS-06 | Google Cloud 때의 IP 읽는 곳 값은 시작을 막는다 | `firebase-hosting`, `load-balancer`, `x-forwarded-for` | 검증 오류 | 단위 | S | `MatfollowPropertiesTests#rejectsUnknownClientIpSource` · 자동 |
| TC-OPS-009 | NFR-OPS-06 | 배포 프로필은 ECS 형식 JSON 로그, CloudFront 클라이언트 IP, 127.0.0.1만 쓴다 | `preview`, `prod` | 루프백 주소, `ecs` 형식과 `service.environment`=프로필, `cloudfront` | 단위 | M | `ProfileConfigTests#deployProfilesUseEcsLogsAndLoopbackOnly` · 자동 |
| TC-OPS-010 | NFR-OPS-06 | (없앰) 로그 한 건이 Cloud Logging 필드를 가진 JSON 한 줄이다 | — | — | — | — | 로그 형식을 Spring Boot 내장 ECS로 바꿔 우리 형식 코드와 시험을 없앰([0025](../decisions/0025-hosting-on-aws.md)). 형식 설정은 TC-OPS-009 |
| TC-OPS-011 | NFR-OPS-06 | (없앰) 로그 수준을 Cloud Logging 심각도로 바꾼다 | — | — | — | — | 로그 형식을 Spring Boot 내장 ECS로 바꿔 우리 형식 코드와 시험을 없앰([0025](../decisions/0025-hosting-on-aws.md)). 형식 설정은 TC-OPS-009 |
| TC-OPS-012 | NFR-OPS-06 | (없앰) 로그를 추적에 잇는다 | — | — | — | — | 로그 형식을 Spring Boot 내장 ECS로 바꿔 우리 형식 코드와 시험을 없앰([0025](../decisions/0025-hosting-on-aws.md)). 형식 설정은 TC-OPS-009 |
| TC-OPS-013 | NFR-OPS-06 | (없앰) 프로젝트 ID가 없으면 추적 필드를 빼고, W3C 형식이 아닌 번호는 무시한다 | — | — | — | — | 로그 형식을 Spring Boot 내장 ECS로 바꿔 우리 형식 코드와 시험을 없앰([0025](../decisions/0025-hosting-on-aws.md)). 형식 설정은 TC-OPS-009 |
| TC-OPS-014 | NFR-OPS-06 | (없앰) 오류 로그에 스택이 붙는다 | — | — | — | — | 로그 형식을 Spring Boot 내장 ECS로 바꿔 우리 형식 코드와 시험을 없앰([0025](../decisions/0025-hosting-on-aws.md)). 형식 설정은 TC-OPS-009 |
| TC-OPS-015 | NFR-OPS-06, NFR-OPS-04 | `traceparent`를 이어받고, 없으면 새로 시작한다 / 활성·준비 검사가 있고 다른 Actuator는 닫혀 있다 | 실제 HTTP | 같은 추적 번호 / liveness·readiness(DB 포함) UP / `env`·`beans`·`info` 404 | API 통합 | M | `OperationalEndpointsTests#continuesTheCallersW3cTrace`, `#startsANewTraceWithoutTraceparent`, `#livenessIsUp`, `#readinessIncludesTheDatabase`, `#healthHidesDetails`, `#otherActuatorEndpointsAreNotExposed` · 자동 |
| TC-OPS-016 | SRS 3.1 | 모든 API가 `/api/v1` 아래다 | 버전 없는 경로 | 404 | 웹 계층 | M | 예정 M3 |
| TC-OPS-017 | NFR-OPS-07 | OpenAPI 3.1 문서가 나오고 깨지는 변경이면 CI가 실패한다 | 필드 삭제 PR | CI 실패 | API 계약 | M | 예정 M3 |
| TC-OPS-018 | SRS 3.1 | 목록은 AIP-158 쪽 나누기를 따른다 | `pageSize` 없음 / 100 / 101, 마지막 쪽 | 20 / 100 / 100으로 맞춤, `nextPageToken`이 빈 문자열 | 웹 계층 | M | 예정 M3 |
| TC-OPS-019 | FR-ADMIN-30 | 점검 모드는 쓰기만 막는다 | 점검 모드 켬, `GET`·`POST` | `GET` 200, `POST` 503과 안내 | API 통합 | M | 예정 3단계 |
| TC-OPS-020 | FR-ADMIN-28, NFR-OPS-02 | 정기 작업 실패를 기록하고 다시 실행한다 | 인허가 API 오류(WireMock) | `sync_runs` 실패 행, 3회까지 간격을 늘려 재시도, 재실행 버튼 | API 통합 | M | 예정 2단계 |
| TC-OPS-021 | NFR-OPS-04 | 배포 뒤 이전 리비전으로 되돌린다 | 미리보기 서비스 | 트래픽 100%가 이전 리비전으로 | 운영 확인 | M | 수동 · M6 완료 기준, 이후 분기 1회 |
| TC-OPS-022 | NFR-OPS-03 | 백업에서 실제로 복구된다 | 임시 RDS 인스턴스 | 복구 4시간 이내, 행 수 일치, 확인 뒤 삭제 | 운영 확인 | M | 수동 · 분기 1회 |
| TC-OPS-023 | NFR-OPS-05 | 알림이 실제로 온다 | 가용성 검사 실패 유도 | 운영자 두 명에게 메일·앱 알림 | 운영 확인 | M | 수동 · M6, 이후 분기 1회 |
| TC-OPS-024 | NFR-SEC-08, NFR-SEC-13 | RDS·CloudFront에서만 되는 설정이 동작한다 | 미리보기 환경 | TLS(`verify-full`) 접속, pgAudit 기록, pg_cron 세션 정리, `CloudFront-Viewer-Address`가 실제 IP | 운영 확인 | M | 수동 · M6, 결과는 결정 기록 |
| TC-OPS-025 | NFR-OPS-01 | 월 가용성과 5xx 비율을 잰다 | 외부 가용성 검사, 로그 기반 지표 | 대시보드에 월 가용성·5xx 비율, 알림 정책 있음 | 운영 확인 | M | 수동 · M6, 이후 월 1회 |
| TC-OPS-026 | NFR-OPS-08 | 대응 안내서대로 따라 할 수 있다 | `docs/runbooks/`의 되돌리기·점검 모드·백업 복구·작업 다시 돌리기·유출 대응 | 미리보기에서 안내서마다 한 번씩 끝까지 수행 | 운영 확인 | M | 수동 · 웹 공개 전 |
| TC-OPS-027 | NFR-OPS-09 | 화면 문구가 한 곳에 모여 있다 | 웹 코드 | 컴포넌트에 직접 쓴 화면 문구 없음 | 정적 검사 | S | 예정 M5 |

### 6.3 SEC: 보안

| 번호 | 요구사항 | 시험 조건 | 사전 조건 / 입력값 | 예상 결과 | 수준 | 우선 | 자동 시험 / 상태 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| TC-SEC-001 | NFR-SEC-12, NFR-OPS-06 | 모든 오류는 ProblemDetail이다 | 400·404·500을 내는 요청 | `application/problem+json`, `type`·`title`·`status`·`code`·`traceId` | 웹 계층 | M | 예정 M3 |
| TC-SEC-002 | SRS 3.1 | 입력 오류는 칸별 `errors[]`를 준다 | 필수 칸 빈 값, 길이 초과 | 400, `errors: [{field, code}]` | 웹 계층 | M | 예정 M3 |
| TC-SEC-003 | NFR-SEC-12 | 오류 응답에 내부 정보가 없다 | DB 오류를 일으키는 요청 | 본문에 예외 이름·SQL·내부 번호(bigint) 없음 | 웹 계층 | M | 예정 M3 |
| TC-SEC-004 | FR-SEO-02 | 주소의 식별자는 `public_id`만 받는다 | 내부 번호로 요청 | 404 | API 통합 | M | 예정 M3 |
| TC-SEC-005 | NFR-SEC-02 | 정렬·필터는 허용한 필드만 받는다 | `orderBy=password`, SQL 조각 | 400 | 웹 계층 | M | 예정 M3 |
| TC-SEC-006 | NFR-SEC-04 | 상태를 바꾸는 요청은 CSRF 토큰이 필요하다 | 운영자 세션, `X-XSRF-TOKEN` 없음 / 있음 | 403 `CSRF_INVALID` / 성공 | 웹 계층 | M | `OperatorSessionTests#logoutWithoutCsrfTokenIsRejected`, `#logoutEndsTheServerSession` · 자동 |
| TC-SEC-007 | NFR-SEC-04 | 로그인 없는 쓰기는 같은 출처만 받는다 | `Origin` 다른 사이트 / `Origin` 없이 `Sec-Fetch-Site: cross-site` 또는 없음 / `Origin` 없이 `same-origin` | 403 `CSRF_INVALID` / 403 / 통과 | API 통합 | M | `InvitationTests#claimFromAnotherSiteIsRejected`, `#claimWithoutAnOriginIsAcceptedOnlyFromTheSameOrigin` · 자동 |
| TC-SEC-008 | NFR-SEC-05 | CORS를 열지 않는다 | 다른 출처의 사전 요청(공개·운영·로그아웃 경로) / 다른 출처의 일반 요청 / 화면 출처의 사전 요청 | 모두 `Access-Control-Allow-*` 헤더 없음(화면은 같은 출처 프록시로 부른다) | API 통합 | M | `CorsTests` · 자동 |
| TC-SEC-009 | NFR-SEC-05 | 보안 헤더가 붙는다 | 공개 페이지 응답 | HSTS, CSP, `nosniff`, `frame-ancestors 'none'`, Referrer-Policy | 화면 흐름 | M | 예정 M5 |
| TC-SEC-010 | NFR-SEC-06 | `v-html`을 쓰면 린트가 실패한다 | `v-html` 넣은 컴포넌트 | `vue/no-v-html` 오류 | 정적 검사 | M | 예정 M5(규칙은 M1에 켜짐, 실패 확인 PR 필요) |
| TC-SEC-011 | NFR-SEC-06 | 사용자 글은 일반 텍스트로 보인다 | 문의 본문 `<script>` | 글자 그대로 표시, 실행 안 됨 | 화면 흐름 | M | 예정 3단계 |
| TC-SEC-012 | NFR-SEC-07 | 커밋에 비밀 값이 있으면 CI가 실패한다 | 가짜 키 | `gitleaks` 실패 | CI | M | 예정: 실패 확인 PR 한 번(형식 검사 때와 같은 방식) |
| TC-SEC-013 | NFR-SEC-01 | 오픈 전 ASVS 5.0 레벨 2·ISMS-P 점검표를 통과한다 | 점검표 | 미충족 항목 0 또는 수용 기록 | 운영 확인 | M | 수동 · 웹 공개 전 1회 |
| TC-SEC-014 | NFR-SEC-09 | 용도별 IAM 역할만 필요한 권한으로 쓴다 | IAM 정책, IAM Access Analyzer | 정해진 역할 외 사용 없음, 액세스 키 없음, 루트 미사용, 사람 계정 MFA | 운영 확인 | M | 수동 · M6, 이후 분기 1회 |
| TC-SEC-015 | NFR-SEC-10 | 외부 액션은 커밋 SHA로 고정하고 빌드마다 SBOM을 만든다 | 워크플로, 빌드 결과물 | 태그로 고정한 액션 0개, 기본 권한 `contents: read`, SBOM 파일 있음 | 정적 검사 | M | 예정 M6(SHA 고정·권한은 M1에 적용) |
| TC-SEC-016 | NFR-SEC-11 | 취약점 신고 창구가 RFC 9116 형식이다 | `/.well-known/security.txt` | `Contact`·`Expires` 필드, 만료 전 | 화면 흐름 | M | 예정 4단계 |
| TC-SEC-017 | NFR-SEC-13 | 클라이언트 IP를 함수 하나에서 앞단 규칙으로 정한다 | `CloudFront-Viewer-Address: 198.51.100.10:46532` / IPv6(대괄호 있음·없음) / 포트 없음·호스트 이름·잘못된 값 / 꾸민 `X-Forwarded-For` | 포트를 뗀 IP / 읽지 못하면 빈 값 / `X-Forwarded-For`는 무시 | 단위 | M | `ClientIpResolverTests` · 자동 |

### 6.4 AUTH: 운영자 로그인, 세션, 권한

공통 사전 조건: 소셜 공급자는 시험 JVM 안에서 뜨는 가짜 OIDC 공급자(`FakeOidcProvider`: 토큰·JWKS 끝점, RS256 ID 토큰, PKCE·nonce 확인)이고, 세션은 인가 요청부터 콜백까지 실제 로그인 흐름으로 만든다(`OperatorLogins`). 근거 결정: [0004](../decisions/0004-authentication.md), [0019](../decisions/0019-operator-login-and-session.md).

| 번호 | 요구사항 | 시험 조건 | 사전 조건 / 입력값 | 예상 결과 | 수준 | 우선 | 상태 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| TC-AUTH-001 | FR-AUTH-01 | 등록된 운영자는 카카오·Google로 로그인한다 | `user_identities`에 있는 (공급자, 번호). 인가 요청은 `scope=openid`, `nonce`, PKCE | 1단계 인증 세션, `principal_name` = 회원 번호 | API 통합 | M | `OperatorLoginTests#registeredOperatorLogsInWithANewSessionId`, `#authorizationRequestAsksOnlyForOpenIdWithNonceAndPkce`(카카오. Google은 같은 코드 경로) · 자동 |
| TC-AUTH-002 | FR-AUTH-01 | 처음 보는 계정은 거부하고 행을 만들지 않는다 | 등록 안 된 번호, 해제된 지정, 끊긴 연결, 탈퇴 회원 | `/admin/login?error=not_registered`, `users`·`user_identities` 행 수 그대로 | API 통합 | M | `OperatorLoginTests#unknownAccountIsRejectedWithoutCreatingRows` 외 3개 · 자동 |
| TC-AUTH-003 | FR-AUTH-02 | 패스키를 거치지 않은 세션은 운영 API를 못 쓴다 | 1단계 세션, `/api/v1/admin/…` | 403 `MFA_REQUIRED`(`GET /admin/me`는 200) | API 통합 | M | `PasskeyTests#adminApiWithOnlyTheSocialLoginNeedsTheSecondFactor` · 자동 |
| TC-AUTH-004 | FR-AUTH-02 | 두 요소를 거친 세션은 운영 API를 쓴다 | OAuth2 + WebAuthn 세션(가짜 인증기) | 200, `factors` = `oauth2`·`passkey`, 세션 번호 바뀜 | API 통합 | M | `PasskeyTests#passkeyLoginAddsTheSecondFactorAndRenewsTheSession` · 자동 |
| TC-AUTH-005 | FR-AUTH-03 | 로그인하면 세션 번호가 바뀐다 | 로그인 전후 세션 번호 | 다름(세션 고정 방지) | API 통합 | M | `OperatorLoginTests#registeredOperatorLogsInWithANewSessionId` · 자동 |
| TC-AUTH-006 | FR-AUTH-03 | 세션 쿠키 속성이 맞다 | 로그인 응답 | 이름 `__session`, Domain 없음, `Path=/`, `Secure`, `HttpOnly`, `SameSite=Lax` | API 통합 | M | `OperatorLoginTests#sessionCookieIsHttpOnlySecureAndLax` · 자동 |
| TC-AUTH-007 | FR-AUTH-03 | 30분 유휴·12시간 절대 만료 | 세션의 유휴 한도, 로그인 시각을 11시간/12시간 1초 전으로 | 유휴 한도 1800초, 유지/만료(401, 세션 행 삭제) | API 통합 | M | `OperatorSessionTests#sessionExpiresAfterThirtyIdleMinutes`, `#sessionEndsTwelveHoursAfterLoginEvenWhenActive`, `#sessionWithinTwelveHoursStays` · 자동 |
| TC-AUTH-008 | FR-AUTH-04, FR-ADMIN-35 | 관리자 해제는 바로 반영된다 | 해제 뒤 같은 세션으로 요청 | 401(세션을 끝냄), 그 세션 행 삭제. 해제 API(`POST /admin/admins/{id}:revoke`)는 그 사람 세션을 모두 지운다 | API 통합 | M | `OperatorSessionTests#revokedOperatorLosesTheSessionOnTheNextRequest`, `AdminsApiTests#revokeEndsTheAppointmentAndEveryOneOfThatPersonsSessions` · 자동 |
| TC-AUTH-009 | FR-AUTH-04 | 역할·권한은 요청마다 DB로 확인한다 | 세션 중 권한 연결 삭제 | 다음 요청 403 | API 통합 | M | `PermissionTests#permissionIsReadFromTheDatabaseOnEveryRequest` · 자동 |
| TC-AUTH-010 | FR-ADMIN-35 | 마지막 소유자는 해제할 수 없다 | 소유자 1명 | 422 `LAST_OWNER_REQUIRED`(소유자 역할 행을 잠가 경합 방지) | API 통합 | M | `AdminServiceTests#lastOwnerCannotBeRevoked`, `#anotherOwnerCanBeRevokedWhileOneRemains` · 자동 |
| TC-AUTH-011 | FR-AUTH-02 | 패스키 등록·해제는 두 요소를 거친 본인 세션에서만(패스키가 없을 때의 첫 등록은 1단계로) | 1단계 세션 / 남의 패스키 / 패스키 없는 1단계 세션 | 403 `MFA_REQUIRED` / 404 / 201 | API 통합 | M | `PasskeyTests#anotherPasskeyNeedsTheSecondFactor`, `#anotherOperatorsPasskeyIsNotFound`, `#firstPasskeyIsRegisteredWithOnlyTheSocialLogin` · 자동 |
| TC-AUTH-012 | FR-AUTH-01 | 로그인 요청에 IP별 요청 제한이 걸린다 | 같은 IP 연속 요청(한도 3) / 다른 IP / 로그인 경로 다섯 곳을 섞어서 / 로그인이 아닌 API / 창 경계·키 수 상한 | 한도 뒤 429 `RATE_LIMITED`, `Retry-After` 1~60초, `no-store` / 영향 없음 / 한 묶음으로 셈 / 제한 없음 / 다음 창에 다시 받음, 표가 차면 새 키를 막음 | API 통합 | S | `LoginRateLimitTests`, `FixedWindowRateLimiterTests` · 자동 |
| TC-AUTH-013 | NFR-SEC-03 | 권한 시험표: 모든 API × 사용자 4종 | [6.4.1](#641-권한-시험표) | 표의 상태 코드 | API 통합 | M | `AdminPermissionMatrixTests` · 자동 |
| TC-AUTH-014 | NFR-SEC-03, NFR-SEC-02 | 권한 이름이 없는 운영 API가 있으면 실패한다 | `@RequiresPermission` 없는 `/admin` 핸들러 | 시험 실패 | 웹 계층 | M | `AdminEndpointInventoryTests` · 자동 |
| TC-AUTH-015 | FR-AUTH-05 | 첫 소유자 계정을 저장소에 식별 값 없이 만든다 | 일회용 관리 명령, 공급자 번호는 실행 때 환경 변수 / 소유자가 이미 있음 | `users`·`user_identities`·`admins` 1행씩과 기록 `bootstrap_owner`, 로그에 번호 없음 / 실패, 변화 없음 | API 통합 | M | `OperatorCommandsTests#firstOwnerIsCreatedFromTheGivenAccount`, `#bootstrapRefusesWhenAnOwnerExists` · 자동 |
| TC-AUTH-016 | FR-AUTH-06 | 로그아웃하면 서버 세션을 지운다 | 로그아웃 뒤 같은 쿠키로 요청 | 204, 쿠키 만료, 세션 행 없음, 401 | API 통합 | M | `OperatorSessionTests#logoutEndsTheServerSession` · 자동 |
| TC-AUTH-017 | FR-AUTH-05, POL-AUTH-06 | 소유자 패스키를 일회용 관리 명령으로 초기화하고 복구를 알린다 | 다른 소유자가 화면에서 / 관리 명령으로 / 알림 주소 없음 / 자기 자신 | 패스키 0개, 세션 끊김, 기록 `passkey_reset`, 운영 알림 주소마다 메일, 재등록 가능 / 같음(`via = command`) / 422 / 422. 2개 이상 등록 안내는 화면(TC-AUTH-022) | API 통합 | M | `PasskeyResetTests`, `OperatorCommandsTests#commandResetsAnOwnersPasskeysAndQueuesTheNotice` · 자동 |
| TC-AUTH-018 | FR-AUTH-02 | 패스키 인증은 1단계 운영자 본인의 패스키로, 등록된 출처에서만 된다 | 다른 운영자의 패스키 / 다른 출처의 서명·등록 / 해제된 운영자 | 401 `PASSKEY_REJECTED`(1단계 세션 유지) / 400 `PASSKEY_INVALID` / 401 | API 통합 | M | `PasskeyTests#passkeyOfAnotherOperatorDoesNotCompleteTheLogin`, `#passkeyLoginFromAnotherOriginIsRejected`, `#registrationFromAnotherOriginIsRejected`, `#revokedOperatorLosesTheTwoFactorSession` · 자동 |
| TC-AUTH-020 | FR-ADMIN-35, POL-ACCT-07 | 운영자는 1회용 초대 링크로만 새로 등록된다 | 초대 → 확인 → 소셜 로그인 / 같은 링크 다시 / 만료·취소·없는 토큰 / 확인 뒤 로그인 전 만료 / 해제됐던 운영자 재초대 | 회원·소셜 계정·지정 생성과 활동 기록 `grant` / 400 `INVITATION_INVALID` / 400 / `?error=invitation_invalid`, 행 없음 / 같은 회원에 새 지정 | API 통합 | M | `InvitationTests` · 자동 |
| TC-AUTH-021 | FR-ADMIN-35 | 역할과 권한 연결을 바꾸고 기록한다 | 역할 만들기·권한 바꾸기 / 없는 권한 / 소유자 권한·기본 역할 삭제 / 쓰는 역할 삭제 / 옛 etag | 201·200과 `grant`·`revoke` 기록 / 400 `UNKNOWN_PERMISSION` / 422 `SYSTEM_ROLE_IMMUTABLE` / 409 / 412 | API 통합 | M | `RolesApiTests` · 자동 |
| TC-AUTH-019 | FR-AUTH-02, POL-AUTH-06 | 마지막 패스키는 해제할 수 없다 | 패스키 2개 중 하나 해제 뒤 나머지 해제 | 204 뒤 422 `LAST_PASSKEY_REQUIRED`, 활동 기록 `passkey_delete` | API 통합 | M | `PasskeyTests#passkeysAreListedAndTheLastOneCannotBeRemoved` · 자동 |
| TC-AUTH-022 | FR-AUTH-01, FR-AUTH-02, POL-AUTH-06 | 화면에서 소셜 로그인 → 첫 패스키 만들기 → 패스키 확인 → 첫 화면 → 로그아웃, 다시 로그인하면 패스키 확인 뒤 처음 열려던 주소로 | 로그인 안 한 `/admin`, 가짜 공급자의 `local-owner`, 가상 인증기, 빈 패스키 이름, `/admin?from=e2e` | `/admin/login?next=…` → `/admin/passkeys` → 이름 오류 안내 → `/admin/login/passkey` → `/admin`과 "하나 더 등록" 안내, 두 요소 뒤 로그인 단계 화면은 첫 화면으로, 로그아웃 뒤 다시 로그인 화면 / 돌아올 주소로 감 | E2E | M | `e2e/admin-login.spec.ts` 첫째·둘째 시험 · 자동(390×844, 1280×800 사진) |
| TC-AUTH-023 | FR-ADMIN-35, POL-ACCT-07 | 화면에서 초대 링크로 새 운영자가 등록된다 | 소유자가 만든 초대 링크, 새 소셜 계정, 가상 인증기 | "초대를 확인했어요", 주소의 토큰이 지워짐 → 소셜 로그인 → 첫 패스키 만들기 → 확인 → 첫 화면에 닉네임·역할 "운영자" | E2E | M | `e2e/admin-login.spec.ts` 둘째 시험 · 자동 |
| TC-AUTH-024 | FR-AUTH-01, POL-ACCT-07 | 화면이 로그인·초대 실패를 안내한다 | 등록 안 된 계정 / 잘린 초대 링크 / 형식은 맞지만 없는 토큰 | "등록된 운영자 계정이 아니에요" / "초대 링크가 잘렸어요" / "쓸 수 없는 초대예요", 주소의 토큰 지워짐 | E2E | M | `e2e/admin-login.spec.ts` 셋째·넷째 시험 · 자동 |

#### 6.4.1 권한 시험표

설계가 정한 형식이다. 새 API를 만들면 필요한 권한 이름과 함께 한 줄을 더해야 CI가 통과한다. 표의 원본은 `AdminPermissionMatrixTests.ROWS`이고(결정 0021), 이 표는 그 견본이다.

| API | 필요한 권한 | 비회원 | 2단계 전 운영자 | 권한 없는 운영자 | 권한 있는 운영자 |
| --- | --- | --- | --- | --- | --- |
| `GET /api/v1/places/{id}` | 공개 | 200 | 200 | 200 | 200 |
| `POST /api/v1/inquiries` | 공개(CSRF 대신 출처 확인) | 201 | 201 | 201 | 201 |
| `GET /api/v1/admin/inquiries` | `inquiry.read` | 401 | 403 | 403 | 200 |
| `POST /api/v1/admin/visits/{id}:publish` | `place.publish` | 401 | 403 | 403 | 200 |
| `GET /api/v1/admin/audit-logs` | `audit.read` | 401 | 403 | 403 | 200 |
| 숨김 처리된 가게 `GET /api/v1/places/{id}` | 공개 | 404 | 404 | 404 | 404 |

Phase 2에 회원과 다른 회원 두 열을 더한다(남의 비공개 자원은 404).

### 6.5 ADMIN: 관리자 근거 입력과 관리자 화면

공통 사전 조건: 두 요소를 거친 운영자 세션, 해당 권한 있음. 개발 3단계(관리자 입력 도구)에서 만든다.

| 번호 | 요구사항 | 시험 조건 | 사전 조건 / 입력값 | 예상 결과 | 수준 | 우선 | 상태 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| TC-ADMIN-001 | FR-ADMIN-06 | 유튜브 링크를 해석한다 | `youtu.be/ID`, `youtube.com/watch?v=ID&t=30`, `/shorts/ID`, 잘못된 주소 | 플랫폼·형식·콘텐츠 번호 / 잘못된 주소는 400 | 단위 | M | 예정 3단계 |
| TC-ADMIN-002 | FR-ADMIN-06 | 이미 있는 영상이면 그 콘텐츠를 연다 | 같은 영상 다른 주소 형식 | 새 행 없이 기존 콘텐츠 | API 통합 | M | 예정 3단계 |
| TC-ADMIN-003 | FR-ADMIN-04 | 링크를 대기열에 넣고 휴대폰에서도 넣는다 | 390×844 화면에서 붙여넣기 | 대기열에 1건 | 화면 흐름 | M | 예정 3단계 |
| TC-ADMIN-004 | FR-ADMIN-05 | 연 링크에 "입력 중" 표시가 붙고 30분 저장이 없으면 풀린다 | 운영자 A가 엶, 시계 31분 | B에게 입력 중 표시 / 31분 뒤 풀림 | API 통합 | S | 예정 3단계 |
| TC-ADMIN-005 | FR-ADMIN-03 | 늦게 저장한 쪽은 412로 막는다 | A·B가 같은 ETag로 읽고 A 저장 뒤 B 저장 | B는 412, 다시 읽기 안내 | API 통합 | M | 예정 3단계 |
| TC-ADMIN-006 | FR-ADMIN-09 | 상호·별칭으로 우리 가게와 인허가 식당을 함께 찾는다 | `을지로 노가리`, 초성 `ㅇㅈㄹ` | 두 출처 결과 | API 통합 | M | 예정 3단계 |
| TC-ADMIN-007 | FR-ADMIN-09 | 인허가 식당을 고르면 우리 가게로 등록된다 | 인허가 관리번호 | `places` 1행, 관리번호 연결, 출처 `license` | API 통합 | M | 예정 3단계 |
| TC-ADMIN-008 | FR-ADMIN-09 | 어디에도 없는 가게는 직접 등록하고 중복을 먼저 찾는다 | 인허가에 같은 상호·주소 있음 / 없음 | 있으면 후보 제시 / 없으면 출처 `manual`로 등록 | API 통합 | M | 예정 3단계 |
| TC-ADMIN-009 | FR-ADMIN-10 | 장면 시각은 0 이상, 영상 길이 이하 | -1초, 0초, 길이+1초 | 400, 저장, 400 | 웹 계층 | S | 예정 3단계 |
| TC-ADMIN-010 | FR-ADMIN-11 | 공개 체크리스트 네 항목을 모두 거쳐야 공개된다 | 한 항목 빠짐 / 모두 체크 | 422 / `published`, 공개 시각 기록 | API 통합 | M | 예정 3단계 |
| TC-ADMIN-011 | FR-ADMIN-11 | 사유를 골라 가게 하나만 제외한다 | 영상 하나에 가게 셋, 하나 제외 | 둘 공개, 하나 `skipped`와 사유 | API 통합 | M | 예정 3단계 |
| TC-ADMIN-012 | FR-ADMIN-34 | 화면 문구에 금지어를 쓰면 막는다 | 방문 요약에 `○○ 추천` | 422 | API 통합 | M | 예정 3단계 |
| TC-ADMIN-013 | FR-ADMIN-25, NFR-PRIV-03 | 모든 쓰기가 활동 기록에 전·후 값과 남는다 | 가게 이름 수정 | `admin_audit_logs`에 운영자·IP·대상·전후 값 | API 통합 | M | 예정 3단계 |
| TC-ADMIN-014 | FR-ADMIN-02 | 여러 줄 처리는 대상 수를 확인하고 성공·실패 수를 보인다 | 5줄 공개 중 1줄 실패 | 확인 창 "5건", 결과 "성공 4·실패 1" | 화면 흐름 | S | 예정 3단계 |
| TC-ADMIN-015 | FR-ADMIN-26 | 변경 이력에서 이전 값으로 되돌리고 그것도 새 변경으로 남는다 | 두 번 고친 가게 | 이전 값 복원, 이력 3건 | API 통합 | S | 예정 3단계 |
| TC-ADMIN-016 | FR-ADMIN-36 | 휴지통에서 되살린다(영구 삭제 없음) | 삭제 표시한 가게, `trash.restore` 권한 | `deleted_at` 비워짐, 영구 삭제 API 없음 | API 통합 | S | 예정 3단계 |
| TC-ADMIN-017 | FR-ADMIN-22 | 노출 조치 기간 숨김은 끝나면 자동으로 다시 보인다 | 기간 숨김 `ends_at` 지남 | 공개 페이지 200 | API 통합 | M | 예정 3단계 |
| TC-ADMIN-018 | FR-ADMIN-21 | 개인정보 요청은 10일 기한까지 남은 날을 보이고 내보낸 파일은 3일 뒤 지운다 | 접수 뒤 8일 / 내보내기 뒤 3일 | 남은 날 2 / 파일 없음 | API 통합 | M | 예정 3단계 |
| TC-ADMIN-019 | FR-ADMIN-01 | 화면마다 로딩·빈 상태·오류·권한 없음·성공 상태가 있다 | 각 관리자 화면 | 다섯 상태 화면 | 화면 부품 | S | 예정 3단계 |
| TC-ADMIN-020 | FR-ADMIN-07 | 제목·채널·게시일은 사람이 확정한다 | 새 영상 링크 | 확정하기 전에는 저장 안 됨, oEmbed 조건 확인 전에는 값을 자동으로 채우지 않음 | 화면 흐름 | M | 예정 3단계 |
| TC-ADMIN-021 | FR-ADMIN-08 | 프로그램 고정 출연자를 기본으로 채우고 게스트를 더한다 | 고정 출연자 2명 프로그램, 게스트 1명 | 출연 3명 저장, 광고 표시 값 저장 | API 통합 | M | 예정 3단계 |
| TC-ADMIN-022 | FR-ADMIN-12 | 직전 입력값을 기억하고 단축키로 입력한다 | 같은 채널 영상 두 편 연속 | 두 번째 편에 채널·프로그램·출연자 미리 채움, 단축키 동작 | 화면 흐름 | S | 예정 3단계 |
| TC-ADMIN-023 | FR-ADMIN-13 | 엑셀 일괄 등록은 정기 작업으로 돌고 행별 결과를 보인다 | 정상 행과 오류 행이 섞인 양식 파일 | 정상 행 등록, 오류 행은 행 번호와 이유, 화면은 진행 상태를 물음(60초 제한 회피) | API 통합 | M | 예정 3단계 |
| TC-ADMIN-024 | FR-ADMIN-16 | 출연자·채널·프로그램을 관리하고 출연자 사진 칸이 없다 | 출연자 등록 | 저장, 사진 입력 칸 없음 | API 통합 | M | 예정 3단계 |
| TC-ADMIN-025 | FR-ADMIN-17 | 인허가 연결 후보를 연결하거나 거절한다 | 후보 연결 / 거절 | 관리번호 연결되어 폐업 자동 반영 / 같은 후보를 다시 만들지 않음 | API 통합 | M | 예정 3단계 |
| TC-ADMIN-026 | FR-ADMIN-18 | 폐업 후보와 다시 확인할 가게 목록 | 마지막 확인 179일·181일, 직접 등록 6개월 경과 | 181일과 6개월 경과만 목록 | API 통합 | M | 예정 3단계 |
| TC-ADMIN-027 | FR-ADMIN-20 | 문의를 처리하고 결과를 회신한다 | 회신 이메일 있는 문의 처리 | 처리 시각 기록, `mail_outbox`에 회신 1행, 유형별 처리 기준 표시 | API 통합 | M | 예정 3단계 |
| TC-ADMIN-028 | FR-ADMIN-23 | 대시보드는 기준을 넘긴 건을 맨 위에 둔다 | 기한 넘긴 문의 1건 | 오늘 할 일 맨 위, 기준 4개 값 표시 | API 통합 | S | 예정 3단계 |
| TC-ADMIN-029 | FR-ADMIN-29 | 시스템 상태를 보인다 | 시스템 상태 화면 | 앱 버전·커밋, 마이그레이션 버전, 마지막 백업 시각, 점검 모드 여부 | API 통합 | S | 예정 3단계 |
| TC-ADMIN-030 | FR-ADMIN-31 | 약관·처리방침은 판으로 게시하고 게시한 판은 고치지 않는다 | 게시한 판 수정 | 422, 새 판으로 게시 | API 통합 | M | 예정 3단계 |
| TC-ADMIN-031 | FR-ADMIN-33 | 공통 코드와 언어별 이름을 관리한다 | 코드 추가 | 저장, 화면 선택지에 반영 | API 통합 | S | 예정 3단계 |
| TC-ADMIN-032 | FR-ADMIN-37 | 주 1회 링크 점검이 삭제·비공개 영상을 알린다 | 가짜 YouTube 응답 404 | 오늘 할 일에 링크 점검 실패, `sync_runs` 기록 | API 통합 | M | 예정 3단계 |
| TC-ADMIN-033 | FR-ADMIN-38 | 권리자 요청은 바로, 나머지는 매일 요약으로 알린다 | 권리자 요청 1건, 일반 문의 3건 | 즉시 메일 2통(운영자 2명), 요약 메일 1통 | API 통합 | M | 예정 3단계 |
| TC-ADMIN-034 | FR-ADMIN-35 | 운영자 등록(초대)은 `admin.manage` 권한으로만 하고 활동 기록에 남는다 | 권한 없는 운영자가 초대 / 소유자가 초대하고 받은 사람이 로그인 | 403 / 초대 `invite`·등록 `grant` 기록 | API 통합 | M | `AdminPermissionMatrixTests`, `InvitationTests#inviteeBecomesAnOperatorByLoggingInThroughTheInvitation` · 자동 |
| TC-ADMIN-035 | FR-INQ-04, POL-OPS-05 | 처리 기한은 접수 다음 날부터 영업일(토·일·공휴일 제외)로 센다 | 2026-12-11(금) 접수, 3영업일 / 2026-12-24(목) 접수, 3영업일 | 2026-12-16(수) / 2026-12-30(수, 성탄절·주말 제외) | 단위 | M | 예정 3단계 |

### 6.6 INQ: 제보·문의(로그인 없이)

| 번호 | 요구사항 | 시험 조건 | 사전 조건 / 입력값 | 예상 결과 | 수준 | 우선 | 상태 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| TC-INQ-001 | FR-INQ-01 | 로그인 없이 문의를 받는다 | 유형, 본문, 회신 이메일 | 201, `inquiries` 1행 | API 통합 | M | 예정 4단계 |
| TC-INQ-002 | FR-INQ-01, NFR-PERF-03 | 문의 접수에는 세션을 만들지 않는다 | 쿠키 없는 요청 | 응답에 `Set-Cookie` 없음 | API 통합 | M | 예정 4단계 |
| TC-INQ-003 | FR-INQ-01 | 필수 칸과 길이를 검사한다 | 빈 본문, 길이 상한 +1, 잘못된 이메일 | 400과 `errors[]` | 웹 계층 | M | 예정 4단계 |
| TC-INQ-004 | FR-INQ-03 | 허니팟 칸을 채우면 받지 않는다 | 숨은 칸에 값 | 저장 안 함(봇에게 실패를 알리지 않는 응답) | API 통합 | M | 예정 4단계 |
| TC-INQ-005 | FR-INQ-03 | 최소 작성 시간보다 빠르면 받지 않는다 | 화면을 연 직후 제출 | 저장 안 함 | API 통합 | M | 예정 4단계 |
| TC-INQ-006 | FR-INQ-03 | IP별 1분 요청 제한 | 같은 IP 연속 제출 | 한도 뒤 429와 `Retry-After` | API 통합 | M | 예정 4단계 |
| TC-INQ-007 | FR-INQ-03 | 서비스 전체 한도는 DB 행 수로 센다 | 최근 1시간 건수가 한도 | 다음 요청 429(IP와 무관) | API 통합 | M | 예정 4단계 |
| TC-INQ-008 | FR-INQ-04 | 메일은 아웃박스에 쓰고 Mailgun이 멈춰도 접수는 성공한다 | Mailgun 가짜 서버 500 | 문의 201, `mail_outbox` 대기 행, Job 재시도 | API 통합 | M | 예정 4단계 |
| TC-INQ-009 | FR-INQ-03 | 제출 중에는 버튼이 비활성화된다 | 두 번 누름 | 요청 1건 | 화면 흐름 | S | 예정 4단계 |
| TC-INQ-010 | FR-INQ-02, NFR-PRIV-04 | 회신 이메일·문의 본문은 처리 완료 뒤 5일 안에 지운다(POL-PRIV-04) | 처리 완료 뒤 4일 / 5일 지남 | 남아 있음 / 이메일·본문 비워짐 | DB 통합 | M | 예정 4단계 |
| TC-INQ-011 | FR-INQ-02 | 회신 이메일은 선택이고 넣으면 수집·이용 동의를 받는다 | 이메일 없음 / 이메일 있고 동의 없음 | 201 / 400 | 웹 계층 | M | 예정 4단계 |
| TC-INQ-012 | FR-INQ-04 | 접수 번호와 목표 처리 기한을 보인다 | 접수 완료 | 접수 번호, 유형별 목표 기한 | 화면 흐름 | M | 예정 4단계 |
| TC-INQ-013 | FR-INQ-05 | 개인정보 요청은 10일 기한과 본인 확인 메일을 만든다 | 삭제 요청 접수 | 기한 = 접수일 + 10일, 확인 링크 메일이 아웃박스에 | API 통합 | M | 예정 4단계 |
| TC-INQ-014 | FR-INQ-06 | 가게 페이지에서 연 문의는 그 가게와 연결된다 | 가게 번호와 요청자 종류(가게 관계자) | 문의에 가게 연결과 요청자 종류 저장 | API 통합 | M | 예정 4단계 |

### 6.7 MAP: 지도 홈

| 번호 | 요구사항 | 시험 조건 | 사전 조건 / 입력값 | 예상 결과 | 수준 | 우선 | 상태 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| TC-MAP-001 | FR-MAP-02 | 위치 권한은 "내 위치"를 누를 때만 묻는다 | 첫 진입 / "내 위치" 누르고 허용 / 거부 | 권한 요청 없이 서울 중심 / 내 주변 / 서울 중심 유지와 안내 | 화면 흐름 | M | 예정 4단계 |
| TC-MAP-002 | NFR-PRIV-01 | 위치를 서버로 보내지 않는다 | 위치 허용 후 지도 이동 | 모든 요청에 좌표가 내 위치로 들어가지 않음(bbox만) | 화면 흐름 | M | 예정 4단계 |
| TC-MAP-003 | FR-MAP-01 | 핀은 bbox 안의 공개 근거 가게만 GeoJSON으로 준다 | bbox, 비공개·숨김 가게 섞음 | RFC 7946 FeatureCollection, 경도·위도 순, 공개만 | API 통합 | M | 예정 4단계 |
| TC-MAP-004 | FR-MAP-01 | 잘못된 bbox를 거부한다 | 값 3개, 서경>동경, 위도 91 | 400 | 웹 계층 | M | 예정 4단계 |
| TC-MAP-005 | FR-MAP-03, FR-MAP-04 | 필터(유튜버, 음식 종류, 영업 중)가 핀과 목록에 같이 걸린다 | 필터 조합 | 목록 결과 = 지도 핀 결과 | 화면 흐름 | M | 예정 4단계 |
| TC-MAP-006 | FR-MAP-04 | 목록은 근거 수 순·가까운 순으로 바꿔 본다 | 정렬 바꾸기 | 순서가 기준대로 | API 통합 | S | 예정 4단계 |
| TC-MAP-007 | FR-MAP-03 | 영업 중 필터는 오늘 요일·자정 넘는 영업을 반영한다 | 금 23시, 금 18:00~토 02:00 가게 | 영업 중으로 나옴 | 단위 | S | 예정 4단계 |
| TC-MAP-008 | SRS 1.3.2 | YouTube 조회수·구독자 수를 보이거나 정렬에 쓰지 않는다 | 화면·API 응답 | 해당 필드 없음 | API 통합 | M | 예정 4단계 |
| TC-MAP-009 | FR-MAP-05 | 핀이 많으면 묶어 보인다 | 같은 영역 핀 50개 | 묶음과 개수, 확대하면 풀림 | 화면 흐름 | S | 예정 4단계 |
| TC-MAP-010 | FR-MAP-06 | 휴대폰은 아래 시트, 넓은 화면은 좌우 분할 | 390×844 / 1280×800 | 시트 접힘·반·전체 / 왼쪽 목록·상세, 오른쪽 지도 | 화면 흐름 | M | 예정 4단계 |
| TC-MAP-011 | FR-MAP-07 | 지도 스타일이 화면 모드를 따른다 | `prefers-color-scheme: dark` | 다크 지도 스타일 | 화면 흐름 | S | 예정 4단계 |
| TC-MAP-012 | FR-MAP-04 | 폐업 가게는 "폐업" 표시로 목록 뒤에 두고 "영업 중" 필터에서 뺀다 | 영업 가게 2곳, 폐업 가게 1곳 | 폐업 가게가 표시와 함께 맨 뒤 / 영업 중 필터에서 빠짐 | API 통합 | M | 예정 4단계 |

### 6.8 PLACE: 가게 페이지

| 번호 | 요구사항 | 시험 조건 | 사전 조건 / 입력값 | 예상 결과 | 수준 | 우선 | 상태 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| TC-PLACE-001 | FR-PLACE-07, FR-PLACE-08 | 지도→가게→영상→길찾기 흐름 | 공개 가게 | 각 단계 화면이 열리고 길찾기가 외부 앱 주소로 이동 | 화면 흐름 | M | 예정 4단계 |
| TC-PLACE-002 | FR-PLACE-02, FR-PLACE-03 | 근거가 위쪽에 있고 영상은 장면 시각부터 재생한다 | 장면 시각 125초 | 임베드 `start=125` | 화면 흐름 | M | 예정 4단계 |
| TC-PLACE-003 | FR-PLACE-04 | 광고 표시가 있으면 배지를 붙인다 | `is_sponsored` 근거 | "광고" 배지 | 화면 부품 | M | 예정 4단계 |
| TC-PLACE-004 | FR-PLACE-07 | 예약 버튼은 링크가 있을 때만 보인다 | 예약 링크 있음 / 없음 | 보임 / 숨김 | 화면 부품 | M | 예정 4단계 |
| TC-PLACE-005 | FR-PLACE-08 | 길찾기 앱을 고르면 기기에 기억한다 | 카카오맵 고름 뒤 다시 방문 | 다음에는 카카오맵으로 바로 | 화면 흐름 | S | 예정 4단계 |
| TC-PLACE-006 | FR-PLACE-05 | 영업시간은 오늘 요일부터 보인다 | 수요일 접속 | 수·목·…·화 순 | 화면 부품 | S | 예정 4단계 |
| TC-PLACE-007 | FR-PLACE-10 | 폐업 가게는 페이지를 남기고 폐업 표시와 근처 근거 가게를 보인다 | `closed` 가게 | 200, 폐업 배지, 근처 가게 목록 | 화면 흐름 | M | 예정 4단계 |
| TC-PLACE-008 | FR-PLACE-11 | 숨김 조치 가게는 404 | 숨김 조치 | 404 | API 통합 | M | 예정 4단계 |
| TC-PLACE-009 | FR-PLACE-02, FR-ADMIN-15 | 업주가 바뀐 가게는 앞선 근거에 "이전 운영자 때 영상"을 붙인다 | 업주 변경일 이전 근거 | 표시 있음 | 화면 부품 | S | 예정 4단계 |
| TC-PLACE-010 | FR-PLACE-01 | 가게 페이지를 서버에서 그린다 | 자바스크립트를 끈 요청 | HTML에 상호·근거·주소가 있음 | 화면 흐름 | M | 예정 4단계 |
| TC-PLACE-011 | FR-PLACE-06 | 마지막 확인일을 보인다 | 확인일이 있는 가게 | 날짜 표시, JSON-LD `dateModified`와 같은 값 | 화면 부품 | M | 예정 4단계 |
| TC-PLACE-012 | FR-PLACE-09 | 카카오맵·네이버 지도에서 보기 링크 | 장소 ID 있음 / 없음 | 링크 보임 / 숨김 | 화면 부품 | S | 예정 4단계 |
| TC-PLACE-013 | FR-PLACE-12, FR-INQ-06 | 가게 관계자 문의 버튼 | 버튼 누름 | 가게가 연결되고 요청자 종류가 가게 관계자로 고른 문의 양식 | 화면 흐름 | M | 예정 4단계 |
| TC-PLACE-014 | FR-PLACE-13 | 정보 수정 제안 버튼 | 버튼 누름 | 정보 오류 유형이 고른 문의 양식 | 화면 흐름 | S | 예정 4단계 |

### 6.9 PAGE, FIND, SEARCH, SAVE, SHARE

| 번호 | 요구사항 | 시험 조건 | 사전 조건 / 입력값 | 예상 결과 | 수준 | 우선 | 상태 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| TC-PAGE-001 | FR-PAGE-01 | 영상 페이지는 그 영상의 공개 근거 가게를 보인다 | `/v/{번호}` | 공개 근거만 | 화면 흐름 | M | 예정 4단계 |
| TC-PAGE-002 | FR-PAGE-02 | 출연자 페이지 제목은 채널 이름을 함께 쓰고 사진이 없다 | `/c/{번호}/{이름}` | "○○ · 채널 영상에 나온 가게 N곳", 이니셜 아이콘, 관계 없음 문구 | 화면 부품 | M | 예정 4단계 |
| TC-PAGE-003 | FR-PAGE-03 | 지역 페이지는 시·군·구 단위만 있다 | `/area/서울/중구`, 조합 주소 | 200 / 404 | API 통합 | S | 예정 4단계 |
| TC-PAGE-004 | FR-PAGE-01 | 영상 페이지는 영상 공개 상태를 따른다 | 근거가 모두 해제된 영상 | 가게 없음 안내 | API 통합 | S | 예정 4단계 |
| TC-PAGE-005 | FR-PAGE-02, FR-ADMIN-34 | 출연자 문구에 "추천·인증"을 쓰지 않는다 | 화면 문구 전체 | 금지어 없음 | 단위 | M | 예정 4단계 |
| TC-PAGE-006 | FR-PAGE-04 | 약관·처리방침·공지는 게시한 최신 판을 보인다 | 판 2개 게시 | 최신 판과 시행일 | 화면 흐름 | M | 예정 4단계 |
| TC-PAGE-007 | FR-PAGE-06 | 공개 화면마다 로딩·빈 상태·오류 상태가 있다 | API 지연·빈 결과·500 | 상태별 화면 | 화면 부품 | S | 예정 4단계 |
| TC-FIND-001 | FR-FIND-01 | 영상 주소를 붙여 넣으면 그 영상의 가게로 간다 | 가게 하나인 영상 / 여러 개 | 가게 페이지로 바로 / 가게 목록 | 화면 흐름 | M | 예정 4단계 |
| TC-FIND-002 | FR-FIND-02 | 여러 유튜브 주소 형식을 같은 영상으로 본다 | `youtu.be`, `watch?v=`, `shorts`, 시간 매개변수 | 같은 결과 | 단위 | M | 예정 4단계 |
| TC-FIND-003 | FR-FIND-03 | 등록되지 않은 영상은 제보로 이어진다 | 없는 영상 | "아직 없어요" 안내와 제보 버튼 | 화면 흐름 | M | 예정 4단계 |
| TC-FIND-004 | FR-FIND-04 | 유튜브가 아닌 주소를 거부한다 | `https://example.com` | 안내 문구, 서버 400 | 웹 계층 | M | 예정 4단계 |
| TC-SEARCH-001 | FR-SEARCH-01 | 띄어쓰기가 달라도 찾는다 | `을지로 노가리` / `을지로노가리` | 같은 결과 | API 통합 | M | 예정 4단계 |
| TC-SEARCH-002 | FR-SEARCH-02 | 초성으로 찾는다 | `ㅇㅈㄹ` | 을지로 가게 | API 통합 | M | 예정 4단계 |
| TC-SEARCH-003 | FR-SEARCH-01 | 유튜버·출연자 이름으로 찾는다 | 출연자 이름 | 그 출연자가 다녀간 가게 | API 통합 | M | 예정 4단계 |
| TC-SEARCH-004 | FR-EVT-01, FR-ADMIN-24 | 결과 0건 검색어를 행동 로그에 남긴다 | 없는 검색어 | 검색 이벤트에 결과 0 | API 통합 | S | 예정 4단계 |
| TC-SEARCH-005 | FR-SEO-06 | 검색 결과 페이지는 검색 노출에서 뺀다 | `/search?q=` | `noindex` | 화면 흐름 | M | 예정 4단계 |
| TC-SEARCH-006 | FR-SEARCH-03 | 결과가 0건이면 제보를 권한다 | 없는 검색어 | 제보 버튼 | 화면 부품 | S | 예정 4단계 |
| TC-SAVE-001 | FR-SAVE-01 | 가 볼 곳·다녀옴을 로그인 없이 기기에 저장한다 | 저장 누름 | 기기 저장소에 남고 서버 요청 없음 | 화면 흐름 | M | 예정 4단계 |
| TC-SAVE-002 | FR-SAVE-01 | 새로 고쳐도 저장이 남는다 | 저장 뒤 새로고침 | 저장 상태 유지 | 화면 흐름 | M | 예정 4단계 |
| TC-SAVE-003 | FR-SAVE-02 | 저장한 가게가 숨겨지거나 폐업하면 표시가 바뀐다 | 저장 뒤 폐업 | 목록에 폐업 표시 | 화면 흐름 | S | 예정 4단계 |
| TC-SHARE-001 | FR-SHARE-01 | Web Share가 되면 기기 공유 창을 연다 | Web Share 지원 브라우저 | `navigator.share` 호출 | 화면 부품 | M | 예정 4단계 |
| TC-SHARE-002 | FR-SHARE-01 | Web Share가 안 되면 링크 복사로 대신한다 | 미지원 브라우저 | 클립보드 복사와 알림 | 화면 부품 | M | 예정 4단계 |
| TC-SHARE-003 | FR-SHARE-02 | 공유 미리보기 이미지는 직접 만들고 유튜브 썸네일을 쓰지 않는다 | 가게 페이지 `og:image` | 우리 이미지 주소 | 화면 흐름 | M | 예정 4단계 |
| TC-SHARE-004 | FR-SHARE-03 | 공유 링크로 들어온 방문을 "공유"로 센다 | 공유 매개변수가 붙은 주소 | 들어온 길 `share` 이벤트 | API 통합 | M | 예정 4단계 |

### 6.10 SEO: 검색 노출, 주소, 캐시

| 번호 | 요구사항 | 시험 조건 | 사전 조건 / 입력값 | 예상 결과 | 수준 | 우선 | 상태 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| TC-SEO-001 | FR-SEO-02 | 이름 부분이 다르면 바른 주소로 301 | `/p/{번호}/옛이름` | 301 `/p/{번호}/새이름` | API 통합 | M | 예정 4단계 |
| TC-SEO-002 | FR-SEO-01 | 대표 주소는 www 하나다 | `matfollow.com` | 301 `www.matfollow.com` | 운영 확인 | M | 예정 M6 |
| TC-SEO-003 | FR-SEO-03 | 검색 노출 기준을 못 채운 가게는 `noindex` | 방문 요약·장면 시각·메뉴 중 하나 빠짐 / 모두 있음 | `noindex` / 색인 허용 | API 통합 | M | 예정 4단계 |
| TC-SEO-004 | FR-SEO-04 | sitemap에는 공개되고 기준을 채운 페이지만 있다 | 기준 미달 가게, 지역 4곳 | sitemap에 없음 | API 통합 | M | 예정 4단계 |
| TC-SEO-005 | FR-SEO-03 | 지역 페이지는 기준 가게 5곳 이상일 때만 노출한다 | 4곳 / 5곳 | `noindex` / 노출 | API 통합 | M | 예정 4단계 |
| TC-SEO-006 | FR-SEO-05, FR-PLACE-06 | 구조화 데이터 Restaurant·VideoObject와 `dateModified` | 가게 페이지 | JSON-LD가 schema.org 형식, `dateModified` = 마지막 확인일 | 화면 흐름 | M | 예정 4단계 |
| TC-SEO-007 | NFR-PERF-03 | 공개 페이지는 공유 캐시에 맞는 헤더를 주고 쿠키를 만들지 않는다 | 비로그인 가게 페이지 | `Cache-Control: public, s-maxage=300`, `Set-Cookie` 없음 | API 통합 | M | 예정 4단계 |
| TC-SEO-008 | NFR-PERF-03 | 근거를 공개하면 5분 안에 페이지에 반영된다 | 공개 뒤 CDN 주소 조회 | 5분 이내 반영 | 운영 확인 | S | 예정 M6 |
| TC-SEO-009 | FR-SEO-06 | `/admin/**`, `/find`, `/search`, `/l/`은 색인에서 뺀다 | 각 주소 | `noindex` 또는 robots 차단 | 화면 흐름 | M | 예정 4단계 |
| TC-SEO-010 | FR-SEO-07 | Search Console·네이버 서치어드바이저에 등록하고 sitemap을 제출한다 | 운영 도메인 | 소유 확인, sitemap 처리됨 | 운영 확인 | M | 수동 · 웹 공개 직후 |

### 6.11 PRIV: 개인정보

| 번호 | 요구사항 | 시험 조건 | 사전 조건 / 입력값 | 예상 결과 | 수준 | 우선 | 상태 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| TC-PRIV-001 | NFR-PRIV-02 | 로그에 토큰·이메일·위치·요청 본문을 남기지 않는다 | 이메일이 든 문의 접수 | 로그에 이메일 없음 | API 통합 | M | 예정 M3(로그)·4단계(문의) |
| TC-PRIV-002 | NFR-PRIV-01 | 행동 로그에 IP·위치가 없다 | 행동 이벤트 | `event_logs`에 IP·좌표 열 없음 | DB 통합 | M | 예정 4단계 |
| TC-PRIV-003 | FR-ADMIN-27 | 관리자 화면의 받는 주소는 가려서 보인다 | 메일 발송 화면 | `a***@…` | 화면 부품 | M | 예정 3단계 |
| TC-PRIV-004 | FR-ADMIN-24 | 숫자만 길게 이어진 검색어는 검색어 분석에서 가린다 | `01012345678` | 목록에 가려짐 | API 통합 | M | 예정 3단계 |
| TC-PRIV-005 | NFR-PRIV-03 | 접속기록·내보내기 점검을 월 1회 한다 | 활동 기록 화면 | 점검자·날짜가 활동 기록에 남음 | 운영 확인 | M | 수동 · 월 1회 |
| TC-PRIV-006 | NFR-PRIV-04 | 처리방침의 보관 기간과 실제 삭제 작업이 일치한다 | POL-PRIV-04 표: 회신 이메일·문의 본문(처리 완료 뒤 5일), 메일 받는 주소(발송 뒤 5일), 운영자 로그인 연결·패스키(해제 뒤 5일), 행동 로그 14개월 | 각 정리 작업이 기간대로 지움 | 운영 확인 | M | 수동 · 웹 공개 전, 이후 분기 1회 |
| TC-PRIV-007 | NFR-PRIV-05 | 유출 대응 안내서로 72시간 통지 모의 훈련을 한다 | 가상 유출 시나리오 | 판단 기준·통지문·연락처 단계를 시간 안에 끝냄 | 운영 확인 | M | 수동 · 웹 공개 전, 이후 연 1회 |
| TC-PRIV-008 | NFR-PRIV-06 | 고유식별정보·카드·계좌를 받지 않고 사업자등록증 사진은 확인 즉시 지운다 | 관계자 확인 처리 | 파일 삭제, 확인 기록만 남음, 해당 입력 칸 없음 | API 통합 | M | 예정 3단계 |

### 6.12 EVT, PERF, A11Y, COMPAT

| 번호 | 요구사항 | 시험 조건 | 사전 조건 / 입력값 | 예상 결과 | 수준 | 우선 | 상태 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| TC-EVT-001 | FR-EVT-04 | 행동을 10건마다 또는 페이지를 떠날 때 한 번에 보낸다 | 10건 발생 / 페이지 이탈 | 요청 1건(`sendBeacon`) | 화면 부품 | M | 예정 4단계 |
| TC-EVT-002 | FR-EVT-04 | 행동 로그 넣기에 실패해도 화면은 그대로다 | 수집 API 500 | 화면 오류 없음, 실패 지표 증가 | 화면 흐름 | M | 예정 4단계 |
| TC-EVT-003 | FR-EVT-01, FR-EVT-02 | 길찾기·예약 클릭과 들어온 길을 남긴다 | 공유 링크로 들어와 길찾기 | `entry=share`, `directions_click` 이벤트 | API 통합 | M | 예정 4단계 |
| TC-EVT-004 | FR-EVT-04 | 한 요청의 여러 줄을 한 번에 넣는다 | 10건 묶음 | 한 문장으로 10행, 서버 메모리 버퍼 없음 | API 통합 | S | 예정 4단계 |
| TC-EVT-005 | FR-EVT-03 | 익명 ID로 방문자를 센다 | 첫 방문·재방문 | 같은 기기 같은 익명 ID, 쿠키를 만들지 않음(공개 캐시 유지) | 화면 부품 | M | 예정 4단계 |
| TC-EVT-006 | FR-EVT-05 | 실제 사용자 웹 성능을 기록한다 | 페이지 방문 | `web-vitals`의 LCP·INP·CLS 이벤트 | 화면 부품 | S | 예정 4단계 |
| TC-EVT-007 | FR-EVT-06 | 화면 오류를 우리 API로 모으고 개인정보를 지운다 | 화면 예외 | `POST /api/v1/client-errors`, 요청 제한, 이메일 형태 값 제거 | API 통합 | S | 예정 4단계 |
| TC-PERF-001 | NFR-PERF-01 | 일반 API p95 300ms, 지도 핀 p95 500ms 이하 | 부하 시험 시나리오 | 기준 이하 | 부하 | M | 수동 · 오픈 전·큰 변경 전 |
| TC-PERF-002 | NFR-PERF-02 | 가게 페이지·지도 홈이 Core Web Vitals 기준 안이다 | Lighthouse CI(휴대폰·데스크톱) | LCP 2.5초·CLS 0.1 이하, TBT로 INP 대리 확인 | 웹 성능 | M | 예정 4단계 |
| TC-PERF-003 | NFR-PERF-04 | DB 연결 한도를 넘는 요청은 기다리다 503으로 끝난다 | 풀 5개 모두 사용 중 | 503, DB 연결 수 그대로 | API 통합 | S | 예정 M6 |
| TC-PERF-004 | NFR-PERF-05 | 외부 호출은 연결 2초·응답 5초에 끊긴다 | WireMock 6초 지연 | 5초 뒤 시간 초과 처리 | API 통합 | M | 예정 2단계 |
| TC-PERF-005 | NFR-PERF-06 | 오픈 규모 부하에서 구성 변경 없이 버틴다 | 최대 4대 기준 부하 시나리오 | 응답 시간 목표 안, DB 연결 80% 미만 | 부하 | S | 수동 · 오픈 전 |
| TC-PERF-006 | NFR-PERF-07 | 행동 로그 크기와 삭제 시간을 지켜본다 | 행 수·삭제 작업 시간 지표 | 1천만 행 또는 느려짐이면 파티션 전환 이슈 | 운영 확인 | C | 수동 · 월 1회 |
| TC-A11Y-001 | NFR-A11Y-02, NFR-A11Y-03 | 키보드만으로 가게 페이지까지 간다 | Tab·Enter만 | 지도 홈→목록→가게 페이지, 초점이 보임 | 화면 흐름 | M | 예정 4단계 |
| TC-A11Y-002 | NFR-A11Y-01 | 자동 접근성 검사에서 심각·중대 위반이 없다 | axe(WCAG 2.2 AA 규칙) | `serious`·`critical` 0건 | 화면 흐름 | M | 예정 M5(로그인)·4단계 |
| TC-A11Y-003 | NFR-A11Y-01 | 화면 읽기 프로그램으로 핵심 흐름을 쓴다 | iOS VoiceOver, Android TalkBack | 핀 목록·길찾기 버튼 이름이 읽힘 | 운영 확인 | S | 수동 · 웹 공개 전 1회 |
| TC-COMPAT-001 | NFR-COMPAT-01 | 핵심 흐름이 휴대폰·데스크톱 브라우저 엔진 모두에서 된다 | Playwright 프로젝트: 휴대폰 WebKit·Chromium(390×844), 데스크톱 Chromium·WebKit·Firefox(1280×800) | TC-PLACE-001, TC-MAP-001 통과 | 화면 흐름 | M | 예정 4단계 |
| TC-COMPAT-002 | NFR-COMPAT-01 | 실제 기기에서 핵심 흐름이 된다 | iOS Safari·Android Chrome, 데스크톱 Chrome·Edge·Safari·Firefox 각 최신 두 판 | 지도→가게→영상→길찾기 정상, 길찾기 앱 전환 | 운영 확인 | M | 수동 · 웹 공개 전 1회 |
| TC-COMPAT-003 | NFR-COMPAT-02 | 카카오톡·네이버 앱 안 브라우저에서 된다 | 실제 기기에서 공유 링크 열기 | 가게 페이지·길찾기·공유 정상 | 운영 확인 | M | 수동 · 웹 공개 전 |
| TC-COMPAT-004 | NFR-COMPAT-03 | 화면 폭 360px에서 깨지지 않는다 | 360×800 | 가로 스크롤 없음, 버튼 겹침 없음 | 화면 흐름 | M | 예정 4단계 |

## 7. Phase 2로 미룬 시험

ERD `smoke-values.sql` 중 회원 기능 표를 쓰는 네 경우는 그 표를 만드는 Phase 2 마이그레이션과 함께 옮긴다([0010](../decisions/0010-phase1-schema-migration.md)). 번호를 미리 잡아 둔다.

| 번호 | 요구사항 | 시험 조건 | 예상 결과 | 상태 |
| --- | --- | --- | --- | --- |
| TC-DATA-101 | Phase 2 | 자기 자신을 맛팔할 수 없다 | `follows` CHECK 위반 | 예정 Phase 2 |
| TC-DATA-102 | Phase 2 | 별점은 1~5 | 0·6 거부, 1·5 통과 | 예정 Phase 2 |
| TC-DATA-103 | Phase 2 | 임시조치는 30일을 넘을 수 없다 | 31일 거부, 30일 통과 | 예정 Phase 2 |
| TC-DATA-104 | Phase 2 | 없는 알림 종류는 거부한다 | `notifications` CHECK 위반 | 예정 Phase 2 |

Phase 2에서 더할 영역: 회원 로그인 4종(네이버 응답 변환 포함), 리뷰 작성·수정 3개월·평균 반영 7일, 신고 한도(10분 1건·하루 3건), 자동 가림 조건, 임시조치, `Idempotency-Key`(같은 키 다른 본문 422, 처리 중 409), 권한 시험표의 회원·다른 회원 열.

## 8. 실행과 기록

| 무엇 | 어디서 | 기록 |
| --- | --- | --- |
| 자동 시험 | PR마다 CI(`./mvnw verify`, 웹 검사) | CI 결과. 필수 검사 `CI 통과` |
| 손으로 하는 케이스 | 미리보기·운영 환경 | 점검 이슈(`type:chore`, 제목 예: `[점검] TC-OPS-022 백업 복구 2027-Q1`)에 결과를 남기고 닫는다 |
| 웹 공개 전 확인 | 미리보기 환경 | 공개 확인 이슈 하나에 `M` 케이스 전부를 체크 목록으로 둔다 |
| 실패 | 어디서든 | [결함 보고서](defect-report.md)대로 이슈를 열고 케이스 번호를 적는다 |

진입·종료 기준과 웹 공개 합격 기준은 [테스트 계획서 7.6](test-plan.md#76-진입종료-기준)과 [7.9](test-plan.md#79-웹-공개-합격-기준)에 있다.

## 9. 문서 유지 규칙

- 새 기능 PR은 이 문서에 케이스를 더하고, 시험 코드가 생기면 상태를 `자동`으로 바꾼다. 같은 PR에서 한다.
- 결함을 고칠 때는 결함을 다시 일으키는 시험부터 쓰고(설계 문서 "테스트" 장), 그 시험을 기존 케이스에 붙이거나 새 케이스로 더한다.
- 시험 이름을 바꾸면 이 문서의 이름도 바꾼다. 시험 이름이 이 문서와 어긋나는지는 PR 리뷰에서 확인한다(자동 대조는 [결함 보고서의 제안](defect-report.md#10-함께-찾은-빈틈과-제안) 참고).
- 5.2의 수는 케이스를 더하거나 상태를 바꿀 때 함께 고친다.
- 요구사항 명세서에 요구사항이 더해지거나 바뀌면 5.3 추적표에 줄을 더하고, 케이스가 없는 Phase 1 요구사항이 남지 않게 한다.

## 변경 이력

| 날짜 | 내용 |
| --- | --- |
| 2026-12-10 | 처음 작성. 기존 자동 시험 63개 연결, 요구사항 명세서 Phase 1 요구사항 148개 추적 |
| 2026-12-10 | M4 PR A: 운영자 로그인·세션 케이스 8개(TC-AUTH-001·002·005~008·016, TC-SEC-006)를 자동 시험과 연결, 공급자는 JVM 안 가짜 OIDC 공급자로(결정 0019) |
| 2026-12-10 | M4 PR B: 패스키 2단계 케이스 TC-AUTH-003·004·011을 자동 시험과 연결하고 TC-AUTH-018·019를 더함. 인증기는 가짜 패스키(`FakePasskey`)로(결정 0020) |
| 2026-12-10 | M4 PR C1: 권한 케이스 TC-AUTH-009·010·013·014를 자동 시험과 연결하고, TC-AUTH-008에 해제 API를 더함(결정 0021) |
| 2026-12-10 | M4 PR C2: 초대·역할 케이스 TC-AUTH-020·021을 더하고, TC-SEC-007·TC-ADMIN-034를 자동 시험과 연결(결정 0022) |
| 2026-12-10 | M4 PR C3: 첫 소유자 명령과 패스키 초기화 케이스 TC-AUTH-015·017을 자동 시험과 연결(결정 0023) |
| 2026-12-10 | M4 PR D: 관리자 로그인 화면 E2E 케이스 TC-AUTH-022~024를 더함(결정 0024) |
| 2026-12-11 | M4 마무리: TC-AUTH-012(로그인 요청 제한)와 TC-SEC-008(CORS)을 자동 시험과 연결(결정 0028) |
