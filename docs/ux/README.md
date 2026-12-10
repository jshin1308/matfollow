# UX/UI 설계 문서

맛팔로우 Phase 1 웹의 화면 구조, 사용자 흐름, 화면별 명세를 담는다. 제품·기술 결정의 원본은 설계 문서 「맛팔로우 처음부터 다시 만들기 설계」(2026-12-10)와 [결정 기록](../decisions/README.md)이고, 이 폴더는 그 결정을 화면 단위로 옮긴 것이다. 결정 기록과 어긋나면 결정 기록이 맞다.

| 문서 번호 | 문서명 | 영문명 | 내용 | 따르는 기준 |
| --- | --- | --- | --- | --- |
| MF-UX-01 | [정보 구조도](information-architecture.md) | Information Architecture (IA) | 메뉴 구성, 화면 계층, URL 구조, 레이블링, 검색 체계 | 정보 구조 4체계(Rosenfeld·Morville) |
| MF-UX-02 | [화면 설계서](ui-specification.md) | UI Specification (Storyboard) | 화면 구성, UI 요소, 기능 동작, 유효성 검사, 빈 상태·오류 상황, 메시지 정의 | 국내 화면 설계서 관행, ISO 9241-110, WCAG 2.2 AA |
| MF-UX-03 | [사용자 플로우](user-flows.md) | User Flow | 사용자 유형, 주요 사용자 행동과 화면 이동 흐름, 분기·예외, 상태 전이 | 태스크 플로우 관행, ISO 5807 흐름도 기호, UML 상태 기계도 |

세 문서는 같은 머리말(문서 정보, 개정 이력, 개요)을 갖고, 고칠 때마다 판과 개정 이력을 올린다. 작성 과정은 ISO 9241-210의 사람 중심 설계 순서(사용 맥락 이해 → 요구사항 정리 → 설계안 → 평가)를 따른다: 사용 맥락과 요구사항은 설계 문서와 요구사항 명세서에서, 설계안은 이 세 문서에서, 평가는 화면 확인(휴대폰·데스크톱)과 화면 흐름 시험에서 한다.

## 1. 규칙

**화면 ID**: `PUB-NN`은 공개 웹, `ADM-NN`은 관리자 화면이다. 관리자 번호의 십의 자리는 메뉴다(0 대시보드·로그인, 1 콘텐츠, 2 운영, 3 분석, 4 기록, 5 설정). 흐름은 `F-NN`이다. 코드·시험·PR에서 화면을 가리킬 때 이 ID를 쓴다.

**데이터 이름**: 화면 칸은 Phase 1 마이그레이션(`api/src/main/resources/db/migration/`)의 `표.열`로 적는다. 열 이름이 바뀌면 이 문서도 같은 PR에서 고친다.

**요구사항 번호**: 요구사항 명세서(`docs/planning/software-requirements-specification.md`)와 서비스 정책서(`docs/planning/service-policy.md`)의 번호(`FR-<영역>-NN`, `NFR-<영역>-NN`, `POL-<영역>-NN`)가 정해지면 화면 설계서의 각 화면에 이어 붙인다.

**제안 표시**: 설계 문서에 없어 이 문서에서 처음 정한 이름(행동 로그 이름, 오류 코드, 권한 이름, 관리자 주소)은 본문에 **제안**으로 적었다. API 명세·M4 권한 목록에서 확정하면 그 이름으로 맞춘다.

**화면 확인**: 화면을 만들면 휴대폰(390×844)·데스크톱(1280×800)으로 찍어 이 문서와 대조한다(프로젝트 규칙).

## 2. 이 문서가 정한 것과 확인이 필요한 결정

설계 문서에 빈 곳을 메우려고 아래를 정했다. 표의 "적용한 안"으로 문서를 썼고, 다른 안을 고르면 해당 문서를 고친다.

| 번호 | 정한 것 | 적용한 안 | 근거 |
| --- | --- | --- | --- |
| D1 | 위치 권한을 묻는 때 | "내 위치" 버튼을 누를 때만 묻는다. 이미 허용한 기기는 묻지 않고 바로 내 위치로 간다 | 페이지를 열자마자 묻는 것은 [Lighthouse가 감점하는 안티패턴](https://developer.chrome.com/docs/lighthouse/best-practices/geolocation-on-start). 설계의 "내 위치 주변을 보여 준다"를 구체화 |
| D2 | 기기 저장 목록의 자리 | 별도 주소 `/saved`(검색 제외) | 설계 주소 표에 없음. Phase 2 계정 저장도 같은 주소를 쓴다 |
| D3 | 제보·문의 화면 | 한 화면 `/contact`에 유형 고르기, 질의로 유형·가게·주소를 미리 채움 | 설계는 버튼만 정함. 바닥글·가게 페이지·영상 링크로 찾기가 같은 화면을 씀 |
| D4 | 개인정보 요청 본인 확인 링크 | 서명한 만료 토큰(24시간), 링크를 연 뒤 버튼을 눌러야 확인 | 토큰을 DB에 저장하지 않음. 메일 보안 검사기의 미리 열기로 확인이 끝나는 일을 막음 |
| D5 | 기기 저장 한도 | 500곳 | 브라우저 저장소 용량 보호. 근거 없는 첫 값 |
| D6 | 관리자 주소 | `/admin/queue`, `/admin/media/{번호}` 등([정보 구조도 4.2](information-architecture.md#42-관리자-화면-목록)) | 설계는 메뉴만 정함 |
| D7 | 패스키 분실 복구와 운영자 지정 방식 | 패스키 복구는 서비스 정책서 POL-AUTH-06대로 소유자가 그 운영자의 패스키를 지우고(당사자·소유자에게 알림 메일, 활동 기록) 다음 로그인 때 다시 등록. 운영자 지정은 소셜 로그인 시도 뒤 소유자가 그 계정을 고름 | 지정 방식은 M4에서 확정. 확정하면 화면 설계서 ADM-55를 고친다 |

## 3. 제안: 코드·스키마·설계 문서 변경

문서화하면서 찾은 빈틈 가운데 코드·마이그레이션·설계 문서를 바꿔야 하는 것이다. 이 PR은 코드와 스키마를 고치지 않는다. 순위는 오픈 전에 꼭 필요한 정도다.

| 번호 | 찾은 것 | 제안 | 바꿀 곳 | 순위 |
| --- | --- | --- | --- | --- |
| P1 | `event_logs` 표 설명은 "API는 메모리 버퍼에 모아 몇 초마다 묶어 넣는다"인데, 설계 "용량과 복원력 기준"은 "서버 메모리에 모았다가 나중에 넣지 않는다"(요청 기준 과금에서 버퍼가 사라짐)로 정했다 | 표 설명을 설계대로 "화면이 묶어 보내고 API는 그 요청 안에서 한 번에 넣는다"로 고친다 | 새 마이그레이션의 `comment on table` | 높음 |
| P2 | `places.verified_at` 설명이 "마지막 확인(직접 등록 재확인)"뿐인데, 설계는 모든 가게에 "마지막 확인일"을 보이고 JSON-LD `dateModified`·180일 재확인에 쓴다 | 모든 가게의 마지막 확인일로 뜻을 넓혀 설명을 고친다 | 새 마이그레이션의 `comment on column` | 중간 |
| P3 | 설계 "회원 기능" 표의 "가 볼 곳 저장: 기기를 바꿔도 남음"이 Phase 1 기기 저장(로그인 없음)과 맞지 않는다 | "Phase 1은 이 기기에만 남고, Phase 2 로그인 뒤 계정으로 옮긴다"로 고친다 | 설계 문서(저장소 밖) | 중간 |
| P4 | YouTube 임베드는 리퍼러로 사이트를 식별해야 하는데([필수 최소 기능](https://developers.google.com/youtube/terms/required-minimum-functionality)), 설계의 보안 헤더 목록에 Referrer-Policy 값이 없다 | `Referrer-Policy: strict-origin-when-cross-origin`을 명시하고, CSP `frame-src`에 YouTube, `script-src`·`connect-src`에 카카오 SDK를 넣는다 | M5 보안 헤더 작업, 설계 "브라우저와 전송" | 높음 |
| P5 | 문의 기한(`inquiries.due_on`)을 영업일로 계산해야 하는데 공휴일 달력을 둘 곳이 없다 | `site_settings`에 연도별 공휴일 목록을 두고 운영 설정 화면에서 고친다(새 표 없이) | API(기한 계산), ADM-50 | 중간 |
| P6 | 영업시간이 요일 반복(`place_hours`)뿐이라 임시 휴무·명절 휴무를 나타낼 수 없어 "영업 중" 필터가 틀릴 수 있다 | Phase 1은 영업시간 메모로 알리고 필터 설명에 한계를 적는다. 제보가 쌓이면 특별 영업일 표를 검토한다 | 다음 단계 검토 | 낮음 |
| P7 | 제보·문의의 회신 이메일 수집·이용 안내를 확인한 기록을 둘 열이 없다 | 법률 검토에서 동의 기록이 필요하다고 하면 `inquiries`에 확인 시각 열을 더한다 | 새 마이그레이션(법률 검토 뒤) | 중간 |
| P8 | 휴대폰에서 유튜브 앱의 공유로 바로 대기열에 넣으려면 웹앱 공유 대상(Web Share Target) 설정이 필요하다 | 운영자 대기열(`/admin/queue`)에 먼저 적용하고, 공개 웹의 "유튜브 공유 메뉴에서 바로 열기"는 0단계 결과로 정한다(설계 "검증 뒤 후보") | 웹 매니페스트(M5 이후) | 낮음 |
| P9 | 설계는 권리자 요청 즉시 알림과 매일 요약 메일을 운영자에게 보낸다고 했지만, 회원 표는 이메일을 저장하지 않아(설계 "개인정보") 운영자 메일 주소를 둘 곳이 없다 | `site_settings`에 운영 알림 받는 주소 목록을 둔다(운영자 개인 계정과 분리한 업무 주소 권장) | API, ADM-50 | 높음 |
| P10 | 0건 검색어를 "입력 대기열 후보로" 보내라고 했지만 `intake_queue.url`이 필수라 검색어를 담을 수 없다 | 대기열 표에 검색어용 칸을 더하거나(주소 선택), 검색어 화면에서 "확인함" 표시만 남긴다. 후자를 권한다(표 변경 없음) | API·ADM-30, 필요하면 마이그레이션 | 낮음 |
| P11 | 권리자 요청으로 출연자 페이지를 검색에서 빼거나 내린 상태를 저장할 열이 `people`에 없다 | `people`에 노출 상태 열(공개·검색 제외·내림)을 더한다 | 새 마이그레이션 | 중간 |

## 4. 참고한 외부 기준

- ISO 9241-110:2020(상호작용 원칙), ISO 9241-210:2019(사람 중심 설계), ISO 5807:1985(흐름도 기호). 표준 원문은 유료라 공개된 요약 기준으로 적용했다.
- Louis Rosenfeld·Peter Morville·Jorge Arango, 『Information Architecture: For the Web and Beyond』 4판(O'Reilly, 2015)의 정보 구조 4체계

- [YouTube API Services 필수 최소 기능](https://developers.google.com/youtube/terms/required-minimum-functionality), [YouTube 플레이어 매개변수](https://developers.google.com/youtube/player_parameters)
- [WCAG 2.2 이해 문서: 2.5.7 끌기 동작](https://www.w3.org/WAI/WCAG22/Understanding/dragging-movements), [2.4.11 가려지지 않는 포커스](https://www.w3.org/WAI/WCAG22/Understanding/focus-not-obscured-minimum)
- [Chrome Lighthouse: 페이지를 열 때 위치 권한 요청](https://developer.chrome.com/docs/lighthouse/best-practices/geolocation-on-start)
- [카카오톡 공유: JavaScript](https://developers.kakao.com/docs/latest/ko/kakaotalk-share/js-link), [카카오맵 모바일 웹 길찾기 링크(데브톡 답변)](https://devtalk.kakao.com/t/url-scheme/149792)
- 개인정보보호법 제15조(수집·이용 동의 고지), 제35조~제37조와 시행령 제41조(정보주체 권리, 10일)

카카오맵·네이버 지도·T맵의 앱 호출 주소(URL Scheme) 공식 문서는 이 작업 환경의 네트워크 정책으로 열지 못했다. 매개변수 이름은 구현 때 각 공식 문서로 확인한다.
