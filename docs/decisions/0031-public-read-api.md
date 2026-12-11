---
status: accepted
date: 2026-12-11
---

# 공개 읽기 API: 콘텐츠 모듈의 읽기 전용 질의 하나로, 목록은 핀 결과를 그대로

## 맥락과 문제

웹 공개(4단계)에 필요한 공개 API(API 명세서 8.1~8.3)를 만든다. 공개 판정(설계 문서 F-07)이 가게(`place`)·근거(`content`)·노출 조치(`operation`) 표에 걸쳐 있어, 각 모듈 API를 엮으면 `place → operation` 순환(설계 문서 2.3이 미뤄 둔 문제)과 가게마다 질의가 반복되는 문제가 생긴다.

## 고려한 선택지

- 위치: 모듈마다 나눠 만들고 이벤트로 조치를 전달 / 공개 읽기 모듈을 새로 둠 / 근거를 가진 `content` 모듈에 읽기 전용 질의 하나
- 지도 아래 목록: 별도 `GET /v1/places`(정렬·쪽 나누기·`near`) / 핀 결과를 그대로 목록으로

## 결정

- 공개 읽기는 **`content` 모듈의 읽기 전용 매퍼(`PublicMapper`) 하나**가 가게·근거·출연자·노출 조치 표를 SQL로 함께 읽는다. 공개 판정은 그 XML의 SQL 조각 한곳에 있다: 지우지 않았고 좌표가 있고 유효한 숨김 조치가 없고 공개 근거(지우지 않은 공개 근거 + 지우지 않고 제외하지 않은 콘텐츠)가 하나 이상. 쓰기는 지금처럼 표 주인 모듈만 한다(설계 문서 2.1). 이렇게 하면 의존 방향(`operation → content → place → shared`)이 그대로고 이벤트가 필요 없다(CQRS의 읽기 모델과 같은 생각).
- **지도 아래 목록은 핀 결과를 그대로 쓴다.** 요구사항이 "목록 결과와 지도 핀 결과가 같다", "가까운 순은 기기에서 계산"(FR-MAP-04)이고 위치를 서버로 보내지 않으므로(POL-LOC-01) `GET /v1/places` 목록과 `orderBy=distance`·`near`는 만들지 않는다. 핀은 대표 순서(설계 문서 F-08: 순위 제외 맨 뒤, 폐업 그 앞, 근거 수 → 최근 공개 순)로 최대 1,000곳이고 주소·음식 종류를 함께 준다.
- 검색은 종류별 최대 20건을 한 번에 주고 쪽을 나누지 않는다(사람이 보는 첫 결과로 충분). 지역 페이지 이름은 따로 코드표를 두지 않고 그 지역 가게 주소의 시·도·시·군·구에서 가장 많은 것을 쓴다.
- 채널 주인 출연자를 콘텐츠 등록 때 기본 출연자로 넣는다(FR-ADMIN-08의 "고정 출연자 기본"을 본인 채널까지 넓힘). 그래서 출연자 페이지·필터·검색이 콘텐츠 출연자 하나만 보면 된다.
- 운영 API의 업무 오류를 API 명세서 6.3의 코드로 맞췄다: `UNSUPPORTED_URL`, `MEDIA_ALREADY_EXISTS`(`existing.publicId` 포함), `INTAKE_ALREADY_CLAIMED`, `VISIT_ALREADY_LINKED`, `PUBLISH_CHECKLIST_INCOMPLETE`, `PLACE_NOT_PUBLISHABLE`(좌표 없는 가게도), `LICENSE_ALREADY_LINKED`.
- 공개 사이트 문서·화면 선택지는 그 표의 주인인 `operation`에 둔다. 공통 코드는 `inquiry_type`·`food_group`만 공개한다.

### 결과

- 좋은 점: 공개 판정이 SQL 한곳이라 화면마다 어긋나지 않고, 한 요청이 질의 몇 개로 끝난다.
- 나쁜 점: `content`의 매퍼가 다른 모듈의 표 이름을 안다. 표를 바꾸는 PR은 `PublicMapper.xml`도 함께 본다(`PublicCatalogApiTests`가 깨져 알린다).
- `food_group` 코드는 아직 넣지 않았다(0016). 넣기 전까지 음식 종류 필터는 비어 있다.

### 확인 방법

- `PublicCatalogApiTests`(공개·숨김·순위 제외·초안, 검색 노출 기준, 폐업과 근처 가게, 영업 중·출연자 필터, 영상·주소 찾기·출연자·지역·검색·사이트맵, 304, 문서·코드), `PublicEndpointInventoryTests`, `ModularityTests`.
