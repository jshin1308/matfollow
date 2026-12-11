# 상세 설계서

| 항목 | 내용 |
| --- | --- |
| 문서 | 상세 설계서(Software Design Description, SDD) |
| 따르는 표준 | IEEE 1016-2009(설계 관점과 설계 요소) |
| 대상 | Phase 1 주요 기능의 처리 로직, 업무 규칙, 예외 처리 |
| 기준 | 설계 문서(2026-12-10), [데이터베이스 설계서](database-design.md), [API 명세서](api-specification.md), 요구사항 명세서(`docs/planning/software-requirements-specification.md`) |
| 작성일 | 2026-12-10 |

## 1. 개요

### 1.1 목적과 범위

이 문서는 기능마다 "무엇을 받아, 어떤 규칙으로 처리하고, 무엇이 잘못될 수 있으며, 그때 어떻게 하는가"를 구현자가 그대로 코드와 시험으로 옮길 수 있는 수준으로 적는다. 시스템 구성은 [아키텍처 설계서](architecture-description.md), 표·제약은 [데이터베이스 설계서](database-design.md), 주소·오류 형식은 [API 명세서](api-specification.md)가 원본이고, 이 문서는 그것들을 가리키며 그 사이의 로직을 채운다.

Phase 1 범위: 지도·가게·영상·출연자·지역 페이지, 영상 링크로 찾기, 검색, 기기 저장, 공유, 제보·문의, 운영자 로그인, 관리자 근거 입력과 운영 도구, 정기 작업. 회원 로그인·리뷰·리스트·맛팔·알림함은 Phase 2다.

### 1.2 IEEE 1016 설계 관점과 이 문서의 대응

IEEE 1016은 설계를 여러 관점(viewpoint)으로 나눠 기술하게 한다. 맛팔로우에 필요한 관점과 그 내용이 있는 곳은 아래와 같다.

| 설계 관점 | 다루는 질문 | 있는 곳 |
| --- | --- | --- |
| 맥락(Context) | 시스템 경계와 외부 행위자 | [아키텍처 설계서](architecture-description.md) 2장 |
| 구성(Composition) | 모듈과 그 책임 | 2장, 아키텍처 설계서 5장 |
| 논리(Logical) | 주요 클래스·타입과 계층 | 2.2 |
| 의존(Dependency) | 모듈 사이 의존 방향 | 2.3 |
| 정보(Information) | 데이터 구조와 무결성 | [데이터베이스 설계서](database-design.md) |
| 인터페이스(Interface) | 외부에 드러나는 계약 | [API 명세서](api-specification.md) |
| 상호작용(Interaction) | 요청 처리 순서 | 아키텍처 설계서 4장, 각 기능의 "처리" |
| 상태 동역학(State dynamics) | 상태 전이 | 데이터베이스 설계서 7장, 각 기능의 "상태" |
| 알고리즘(Algorithm) | 판정·계산 규칙 | 3장의 각 기능 |
| 자원(Resource) | 연결·시간·용량 한도 | 2.4 |

### 1.3 기능 목록

| ID | 기능 | 모듈 | 단계 |
| --- | --- | --- | --- |
| F-01 | 콘텐츠 링크 해석 | content | 3단계 |
| F-02 | 입력 대기열과 동시 입력 막기 | content | 3단계 |
| F-03 | 근거 입력과 공개 | content | 3단계 |
| F-04 | 가게 등록과 인허가 연결 | place | 2~3단계 |
| F-05 | 영업 상태 이력과 폐업 반영 | place | 2단계 |
| F-06 | 노출 조치 | operation | 4단계 |
| F-07 | 공개·검색 노출 판정 | place, content | 4단계 |
| F-08 | 지도 핀·목록·검색 | place | 4단계 |
| F-09 | 영상 링크로 찾기 | content | 4단계 |
| F-10 | 영업 중 판정 | place | 4단계 |
| F-11 | 제보·문의 접수 | operation | 4단계 |
| F-12 | 개인정보 요청 처리 | operation | 4단계 |
| F-13 | 메일 발송(아웃박스) | operation | 4단계 |
| F-14 | 운영자 로그인과 세션 | operation(shared 보안) | M4 |
| F-15 | 역할·권한·관리자 지정 | operation | M4 |
| F-16 | 활동 기록·변경 이력·되돌리기 | operation | M4·3단계 |
| F-17 | 동시 수정 막기(ETag) | shared | 3단계 |
| F-18 | 행동 로그 수집 | operation | 4단계 |
| F-19 | 금지어 검사 | operation | 3단계 |
| F-20 | 점검 모드 | shared | 4단계 |
| F-21 | 근거 링크 점검 | content | 4단계 |
| F-22 | 판 관리(약관·메일 템플릿)와 휴지통 | operation | 3~4단계 |
| F-23 | 기기 저장과 공유 | web | 4단계 |
| F-24 | 영업일과 처리 기한 계산 | shared | 4단계 |

요구사항 명세서의 요구사항 번호(`FR-<영역>-NN`)와 이 표의 연결은 요구사항 명세서의 추적표가 원본이다. 각 기능의 "관련 요구사항"에는 영역만 적는다.

## 2. 설계 관점 요약

### 2.1 구성

| 모듈 | 책임 | 가진 표(쓰기 주인) |
| --- | --- | --- |
| `shared` | 오류 응답, 클라이언트 IP, 외부 HTTP 시간 제한, `public_id`, 목록 토큰, ETag, 점검 모드 필터, NFC 정규화 | 없음 |
| `place` | 가게·인허가·영업 상태·지도·검색·지역 | `license_places`, `places`, `place_*` 6개 |
| `content` | 플랫폼·출연자·채널·프로그램·콘텐츠·근거·대기열·링크 해석 | `platforms`, `people`, `channels`, `programs`, `program_hosts`, `media_items`, `media_people`, `visits`, `visit_menus`, `intake_queue` |
| `operation` | 문의·노출 조치·관리자·권한·활동 기록·설정·문서·메일·행동 로그 | 나머지 |
| API 안의 예약 작업([0005](../decisions/0005-hosting-on-aws.md)). `pg_dump` 백업은 서버 타이머 | 인허가 동기화, 메일 발송, 정리, 링크 점검, 백업 | 같은 DB를 실행 역할로 씀 |

한 표의 쓰기는 주인 모듈만 한다. 다른 모듈은 주인 모듈의 공개 API(바깥 패키지의 public 타입)로 읽고 쓴다.

### 2.2 논리(계층)

```
com.matfollow.<모듈>
  <공개 타입>          다른 모듈이 부르는 API(예: PlaceLookup, PlaceVisibility)
  web/                 @RestController, 요청·응답 record(Bean Validation)
  application/         @Service, @Transactional, 권한(@PreAuthorize), 활동 기록 호출
  domain/              순수 Java: 판정·계산(예: OpeningHours, RestrictionPolicy)
  persistence/         MyBatis @Mapper 인터페이스 + XML(src/main/resources/mapper/<모듈>/)
```

- 트랜잭션 경계는 `application` 서비스 메서드 하나다. 컨트롤러는 트랜잭션을 열지 않는다.
- `domain`은 Spring과 DB를 모른다. 단위 시험(JUnit)으로 판정 규칙을 빠짐없이 덮는다.
- 매퍼 결과는 Java record로 받고, 매퍼 쿼리마다 Testcontainers 시험이 있다([0003](../decisions/0003-database-and-data-access.md)).

### 2.3 의존

예상 의존: `content → place`(가게 찾기·공개 가능 여부), `operation → place`(노출 조치 대상), `place → operation`(지금 유효한 노출 조치 확인). `place`와 `operation`이 서로 필요하므로, 노출 조치 확인은 `place`가 자기 모듈 안에서 `place_restrictions`를 읽는 읽기 전용 질의로 두거나, `operation`이 조치 시작·종료 때 Spring 이벤트를 내고 `place`가 받게 해 고리를 끊는다. → 정함([0031](../decisions/0031-public-read-api.md)): 공개 판정이 필요한 읽기는 `content` 모듈의 읽기 전용 질의(`PublicMapper`)가 가게·근거·노출 조치 표를 함께 읽는다. 쓰기는 주인 모듈만 하고, `place → operation` 의존은 만들지 않는다.

### 2.4 자원

| 자원 | 한도 | 근거 |
| --- | --- | --- |
| DB 연결 | 인스턴스당 Hikari 5, 최대 4대 | 설계 문서 용량 기준 |
| DB 연결 대기 | 3초 넘으면 503 `UNAVAILABLE` | 요청이 쌓여 DB가 넘치지 않게 |
| 외부 HTTP | 연결 2초, 응답 5초 | 설계 문서 |
| 요청 시간 | 60초 안(CloudFront 원본 응답 시간 제한으로 설정). 그보다 긴 일은 일회성 작업 | 배포 가이드 4.7절 |
| 지도 핀 응답 | 최대 1,000개 | API 명세서 8.2 |
| 목록 | `pageSize` 최대 100 | AIP-158 |

## 3. 설계 요소

각 기능은 같은 항목으로 적는다. **목적**, **입력·출력**, **처리**, **업무 규칙**, **예외**, **데이터**, **시험 관점**. 상태가 있으면 **상태**를 더한다.

---

### F-01 콘텐츠 링크 해석

**목적**: 운영자가 붙여 넣거나 방문자가 입력한 영상 주소에서 플랫폼·형식·콘텐츠 번호를 알아내고, 같은 영상은 한 번만 등록되게 한다. 관련 요구사항 영역: ADMIN, FIND.

**입력·출력**: 주소 문자열(500자 이하) → `ParsedLink { platformCode, externalId, canonicalUrl, startSec? }` 또는 `UNSUPPORTED_URL`.

**처리**:

1. 앞뒤 공백을 지우고 `https://`가 없으면 붙인다. `http`는 `https`로 바꾼다.
2. 표준 URL 파서로 나눈다(문자열 정규식만으로 자르지 않는다). 호스트를 소문자로 바꾸고 `www.`·`m.`·`music.`을 뗀다.
3. 플랫폼별 해석기를 차례로 묻는다. 해석 규칙은 코드에 두고(플랫폼별 parser와 시험), DB에 정규식을 두지 않는다(ERD v16 결정).
4. YouTube 해석기(Phase 1 유일)가 받는 형식:

   | 형식 | 예 | 콘텐츠 번호 위치 |
   | --- | --- | --- |
   | 일반 | `youtube.com/watch?v=ID` | `v` 매개변수 |
   | 짧은 주소 | `youtu.be/ID` | 첫 경로 조각 |
   | Shorts | `youtube.com/shorts/ID` | 두 번째 경로 조각 |
   | 라이브 | `youtube.com/live/ID` | 두 번째 경로 조각 |
   | 임베드 | `youtube.com/embed/ID`, `youtube-nocookie.com/embed/ID` | 두 번째 경로 조각 |

   콘텐츠 번호는 `^[A-Za-z0-9_-]{11}$`여야 한다. `t`·`start` 매개변수(`90`, `1m30s`)가 있으면 초로 바꿔 `startSec`로 돌려준다(장면 시각 입력 도움, 저장은 운영자가 확정).
5. 정규 주소는 `https://www.youtube.com/watch?v=ID`다. 재생 목록(`list`)·추적(`si`, `feature`) 매개변수는 버린다.
6. 등록할 때는 `(platform_code, external_id)`로 찾는다. 있으면 새로 만들지 않고 409 `MEDIA_ALREADY_EXISTS`와 그 `publicId`를 돌려줘 화면이 그 콘텐츠를 연다(설계 문서 "이미 있으면 그 콘텐츠를 연다"). 삭제 표시된 행이면 되살리기를 제안한다.

**업무 규칙**: 제목·채널·게시일은 사람이 확인해 입력한다. YouTube API 데이터로 자동 채우거나 판정하지 않는다(oEmbed 사용 조건 확인 전에는 미리보기 값을 칸에 자동으로 채우지 않음).

**예외**: 지원하지 않는 호스트, 번호 형식 불일치, 채널·재생 목록 주소 → 400 `UNSUPPORTED_URL`. 주소가 500자를 넘음 → 400 `VALIDATION_FAILED`.

**데이터**: `media_items.platform_code`, `external_id`, `url`. `intake_queue.platform_code`, `external_id`.

**시험 관점**: 형식 5가지 × (`www`/`m`/없음) × (`t` 있음/없음), 잘못된 번호 길이, 다른 호스트를 흉내 낸 주소(`youtube.com.evil.example`), 중복 등록.

---

### F-02 입력 대기열과 동시 입력 막기

**목적**: 휴대폰에서 모은 링크를 데스크톱에서 하나씩 꺼내 입력하고, 두 운영자가 같은 영상을 동시에 입력하지 않게 한다. 관련 요구사항 영역: ADMIN.

**처리**:

- 넣기: F-01로 해석해 `intake_queue`에 `waiting`으로 넣는다. 같은 `(platform_code, external_id)`가 대기열에 `waiting`·`in_progress`로 있거나 이미 콘텐츠가 있으면 새로 넣지 않고 그 항목을 돌려준다(200).
- 잡기(`:claim`): 한 문장으로 원자적으로 처리한다.

  ```sql
  update app.intake_queue
     set status = 'in_progress', claimed_by = #{adminId}, claimed_at = now()
   where id = #{id}
     and (status = 'waiting'
          or (status = 'in_progress' and (claimed_by = #{adminId} or claimed_at < now() - interval '30 minutes')))
  ```

  바뀐 행이 0이면 409 `INTAKE_ALREADY_CLAIMED`(지금 잡은 사람의 닉네임과 잡은 시각을 함께 줌).
- 저장할 때마다 `claimed_at`을 지금으로 미룬다. 30분 동안 저장이 없으면 다른 운영자가 잡을 수 있다(별도 작업 없이 위 조건으로 풀림).
- 놓기(`:release`): 잡은 본인만. `waiting`으로 되돌리고 두 칸을 비운다.
- 콘텐츠를 만들면 `media_item_id`를 잇는다. 근거가 하나 이상 공개되면 `published`, 영상 전체를 제외하면 `skipped`.

**업무 규칙**: 마지막 저장은 F-17(ETag)이 한 번 더 막는다. 대기열의 잡기는 "누가 하고 있는가"를 보이는 것이고, 데이터 덮어쓰기는 ETag가 막는다.

**상태**: [데이터베이스 설계서](database-design.md) 7.2.

**예외**: 없는 항목 404, 남이 잡은 항목 놓기 409 `INTAKE_ALREADY_CLAIMED`.

**시험 관점**: 두 운영자 동시 잡기(한쪽만 성공), 30분 경과 뒤 잡기, `intake_queue_claim_check`.

---

### F-03 근거 입력과 공개

**목적**: 영상 1편·가게 1곳의 입력을 2분 안에 끝내고, 가게(근거)마다 공개·제외를 정한다. 관련 요구사항 영역: ADMIN, DATA.

**처리(입력 흐름)**:

1. 링크 붙여넣기(F-01) → 콘텐츠 등록 또는 기존 콘텐츠 열기.
2. 제목·채널·게시일 확정. 채널이 등록된 채널과 맞으면 고른다. 직전 입력값(채널·프로그램·출연자)을 화면이 기억한다.
3. 출연자: 프로그램 고정 출연자(`program_hosts`)를 기본으로 채우고 게스트만 더한다(`media_people`). 콘텐츠별 출연자가 없으면 표시할 때 프로그램 고정 출연자 → 채널 대표(`owner_person_id`) 순으로 쓴다.
4. 광고 표시(`is_sponsored`): 영상에 보이는 표시만 근거로 한다.
5. 가게 연결: 상호·별칭·초성으로 우리 가게와 인허가를 함께 검색한다(F-04). 인허가를 고르면 우리 가게로 등록되고, 어디에도 없으면 그 자리에서 직접 등록한다. 연결하면 `visits`에 `draft` 행이 생긴다.
6. 장면 지정: "지금 장면" 버튼으로 플레이어 재생 시각을 `scene_sec`(초)에 넣는다. 메뉴는 선택(`visit_menus`).
7. 공개(`:publish`): 근거마다 체크리스트를 거친다.

**공개 체크리스트**(서버가 다시 확인):

| 항목 | 서버 확인 |
| --- | --- |
| 가게를 특정할 수 있음 | 가게가 삭제 표시되지 않았고 좌표(`geom`)가 있음 |
| 광고 표시를 확인함 | 요청 본문의 확인 값 `sponsorChecked = true` |
| 국내 가게 | `places.country_code = 'KR'`(Phase 1) |
| 이해관계 없음 | 요청 본문의 확인 값 `noConflictOfInterest = true` |
| 원 채널 영상(POL-CONT-11) | 요청 본문의 확인 값 `originalSourceChecked = true`. 개발 3단계에서 구현(IDEA-057) |
| 콘텐츠 정보 확정 | `media_items.title`, `channel_id`, `published_on`이 있음 |

모두 통과하면 한 트랜잭션에서 `visits.status = 'published'`, `published_at`(처음이면 지금, 다시 공개면 기존 값 유지), 콘텐츠의 `status = 'done'`, 대기열 `published`, 활동 기록(`action = 'publish'`)을 쓴다. 하나라도 빠지면 422 `PUBLISH_CHECKLIST_INCOMPLETE`(빠진 항목 목록). 체크리스트 확인 값 자체는 저장하지 않고 활동 기록의 `detail`에 남긴다.

**제외·해제**:

- `:skip`(이 가게만 제외): `draft`에서. `skip_reason` 필수(공통 코드 `skip_reason`).
- `:unlink`(연결 오류 해제): `published`에서. 지우지 않고 `unlinked`로 남긴다. 가게의 공개 근거가 0이 되면 가게 페이지는 404가 된다(F-07).
- 영상 전체 제외(`media_items :skip`): 해외·이해관계 등. 그 영상의 `draft` 근거를 모두 `skipped`로 바꾼다. 이미 공개한 근거가 있으면 422로 막고 먼저 해제하게 한다.
- 다시 연결: 같은 `(place_id, media_item_id)` 행이 있으므로 새 행을 만들지 않고 그 행을 `published`로 바꾼다. `unlinked → draft`는 `published_at`을 지워야 해서 쓰지 않는다([데이터베이스 설계서](database-design.md) 7.1, 12장 제안 2).

**업무 규칙**: 요약(`summary`)은 운영자가 직접 쓰고 영상 내용을 옮겨 적지 않는다. 금지어 검사(F-19)를 거친다. 업주 변경일(`owner_changed_on`)보다 앞선 게시일의 근거는 응답에 `beforeOwnerChange = true`를 붙인다.

**상태**: [데이터베이스 설계서](database-design.md) 7.1.

**예외**: 같은 가게 중복 연결 409 `VISIT_ALREADY_LINKED`, 체크리스트 미완료 422, 좌표 없는 가게 422 `PLACE_NOT_PUBLISHABLE`, 동시 수정 412.

**시험 관점**: 부분 공개(영상 하나의 가게 셋 중 둘만), 해제 뒤 다시 연결(같은 행, `published_at` 유지), 공개 시각 없는 공개가 DB에서 막힘, 새 영상 48시간 SLI 계산(`media_items.published_on` → `visits.published_at`).

---

### F-04 가게 등록과 인허가 연결

**목적**: 가게 키는 내부 번호이고, 인허가 관리번호는 있으면 잇는 값이다. 같은 가게가 두 번 등록되지 않게 한다. 관련 요구사항 영역: ADMIN, DATA.

**처리**:

1. 운영자가 상호·주소를 입력하면 먼저 `places`(이름·별칭·초성)와 `license_places`(이름, 좌표 거리)를 함께 검색한다.
2. 인허가를 고르면: `source = 'license'`, `license_mgmt_no`, 이름·주소·좌표를 인허가에서 복사(`coord_source = 'license'`), `places.status`는 인허가 영업 여부로 첫 `place_status_events`를 넣어 맞춘다.
3. 어디에도 없으면 직접 등록: `source = 'manual'`, 관리번호 비움, 상호·주소는 공식 홈페이지·SNS에서 확인한 값, 운영자가 지도에서 핀을 찍음(`coord_source = 'manual'`). 카카오 검색 결과 좌표는 쓰지 않는다.
4. 공통: `public_id`(아래 생성 규칙), `slug`(상호에서 공백을 하이픈으로, 기호 제거, 120자 이하), 국가 `KR`, 시간대 `Asia/Seoul`, 시·군·구 코드(법정동코드 앞 5자리)와 `admin_area`·`locality`.
5. 연결 후보: 매일 동기화가 직접 등록 가게와 `search_key`가 같고 좌표가 50m 안인 새 인허가를 `place_license_candidates(pending)`로 만든다. 자동으로 합치지 않는다. 운영자가 `:link`하면 그 가게의 `source`·`license_mgmt_no`를 채우고 그때부터 폐업도 자동 반영된다. `:reject`면 `rejected`로 남겨 다시 후보로 올리지 않는다.
6. 재확인: 마지막 확인(`verified_at`)이 6개월을 넘은 직접 등록 가게를 대시보드 "다시 확인할 가게"에 올린다. 모든 가게는 180일이 지나면 같은 목록에 오른다(SLO).

**`public_id` 생성(공통)**: 보안 난수(`SecureRandom`)로 `[a-z0-9]` 10자를 만든다(36^10 ≈ 3.7 × 10^15). 고유 위반이면 최대 3번 다시 만든다. 순서·시각이 드러나지 않는다.

**좌표 변환**: 인허가 좌표(EPSG:5174)는 적재할 때 `ST_Transform(ST_SetSRID(ST_MakePoint(x, y), 5174), 4326)::geography`로 바꾼다. 5174의 Bessel 타원체 변환 정확도는 2단계 적재 때 표본 30곳을 지도와 대조해 확인한다.

**업무 규칙**: 인허가 한 건은 우리 가게 하나에만(`places_license_mgmt_no_key`). 이름은 NFC로 바꿔 저장한다.

**예외**: 이미 연결된 관리번호 409 `LICENSE_ALREADY_LINKED`, 시·군·구 코드 형식 400.

**시험 관점**: 같은 관리번호 두 가게(막힘), 삭제 표시 뒤 같은 관리번호 재등록(허용), 후보 생성 조건, `slug` 생성(한글·숫자·기호).

---

### F-05 영업 상태 이력과 폐업 반영

**목적**: 유튜브에 나온 가게는 폐업·이전이 잦다. 매일 인허가와 맞춰 보고, 바뀐 것 같은 가게는 3영업일 안에 운영자가 확인한다. 관련 요구사항 영역: DATA, OPS.

**처리(인허가 동기화 작업, 매일)**:

1. `sync_runs`에 `job = 'license', status = 'running'`.
2. 공공데이터포털에서 변경분을 받는다(재시도 3번, 간격을 늘림, 연결 2초·응답 5초).
3. `license_places`를 관리번호로 UPSERT하되 `source_updated_at`이 바뀐 행만 갱신한다. 폐업한 곳도 적재한다.
4. 연결된 가게(`places.license_mgmt_no`)의 인허가 영업 여부가 가게의 현재 상태와 다르면 `place_status_events`에 `source = 'license'`, `observed_on`(폐업이면 폐업일, 아니면 동기화 날짜), `evidence`(관리번호·변경일), `sync_run_id`를 넣는다. 트리거가 `places.status`를 맞춘다.
5. 폐업 판정은 자동 반영하되, 대시보드 "폐업 후보"에 올려 운영자가 3영업일 안에 확인한다(SLO). 운영자가 아니라고 판단하면 `source = 'admin'`의 `open` 이력을 더 넣는다(이력은 고치지 않는다).
6. 직접 등록 가게의 연결 후보를 만든다(F-04).
7. 건수와 함께 `status = 'ok'`로 끝낸다. 실패하면 `failed`, `error`(1,000자 이하, 개인정보 없음), 오류 로그 → 알림. 그날 안에 다시 성공시킨다.

**업무 규칙**: `places.status`는 직접 고치지 않는다. 운영자 확인·제보 확인도 이력을 넣는 것으로만 상태를 바꾼다. 최신 판단은 `observed_on desc, id desc`.

**예외**: 원본 API 장애 → 재시도 뒤 `failed`. 일부 행 오류는 그 행만 건너뛰고 건수에 남긴다.

**데이터**: `license_places`, `place_status_events`, `places.status·status_source·closed_on`, `sync_runs`.

**시험 관점**: 상태 이력 반영(트리거), 과거 날짜 이력을 늦게 넣어도 최신 판단 유지, 이력 수정·삭제 거부, WireMock으로 원본 지연·오류.

---

### F-06 노출 조치

**목적**: 가게 정보와 근거는 유지가 원칙이고, 공개한 기준대로 약한 단계부터 조치한다. 관련 요구사항 영역: INQ, ADMIN. 정책은 서비스 정책서(`docs/planning/service-policy.md`).

**처리**:

| 단계 | `kind` | 기간 | 효과(공개 API) |
| --- | --- | --- | --- |
| 1 | `ranking_excluded` | 선택 | 순위·"근거 많은 순" 정렬에서 뺌. 지도·상세는 유지 |
| 2 | `reviews_closed` | 선택 | Phase 2(리뷰). Phase 1에서는 효과 없음 |
| 3 | `hidden` + `ends_at` | 최대 90일 | 가게 페이지 404, 지도·목록·검색·sitemap에서 뺌. 끝나면 자동으로 다시 보임 |
| 4 | `hidden`, `ends_at` 없음 | 없음 | 위와 같음. 사유는 `privacy`·`safety`·`legal`·`evidence_gone`만 |

- "지금 유효함" = `starts_at <= now() and (ends_at is null or ends_at > now())`. 끝난 조치를 지우는 작업은 없다. 판단이 시각으로 하므로 자동으로 풀린다.
- 일찍 끝내기(`:end`): `ends_at`을 지금으로 당기고 `ended_by`를 채운다.
- 모든 조치는 사유·시작일·끝나는 날·승인한 운영자(`approved_by`)를 남기고, 관련 문의가 있으면 `inquiry_id`를 잇는다. 활동 기록 `action = 'restrict'`·`'hide'`.
- 근거 소멸 자동 숨김: 링크 점검(F-21)으로 가게의 공개 근거가 모두 삭제·비공개되면 요청 없이 `hidden`(기간 없음, `evidence_gone`)을 만든다. 근거가 다시 살아나면 운영자가 끝낸다.
- 업주가 바뀐 가게는 숨기지 않고 `owner_changed_on`으로 표시한다(F-03).

**예외**: 90일 초과·예외 사유 없는 무기한 숨김 → 서버가 422 `RESTRICTION_PERIOD_INVALID`(DB CHECK가 마지막 방어).

**시험 관점**: 기간 숨김 종료 시각 전후의 404/200, 순위 제외 가게의 정렬 위치, 근거 소멸 자동 숨김.

---

### F-07 공개·검색 노출 판정

**목적**: 어떤 가게·영상·출연자·지역 페이지를 보이고, 그중 무엇을 검색엔진에 내보낼지 한곳에서 정한다. 관련 요구사항 영역: PAGE, SEO.

**판정(`PlaceVisibility`, `place` 모듈의 공개 타입)**:

| 판정 | 조건 |
| --- | --- |
| 가게 공개 | `deleted_at is null` AND 유효한 `hidden` 조치 없음 AND 공개 근거(`visits.status = 'published' and deleted_at is null`) ≥ 1 |
| 가게 검색 노출(`indexable`) | 가게 공개 AND 운영자가 쓴 요약(`summary`)이 있는 공개 근거 ≥ 1 AND 장면 시각(`scene_sec`)이 있는 공개 근거 ≥ 1 AND 메뉴 ≥ 1 |
| 영상 페이지 공개 | `media_items.deleted_at is null` AND 공개 가게의 공개 근거 ≥ 1 |
| 출연자 페이지 공개·노출 | 삭제 표시 없음 AND 검색 노출 기준을 채운 가게 ≥ 1. 권리자 요청이 확인되면 검색에서 뺌(`noindex`) |
| 지역 페이지 노출 | 검색 노출 기준을 채운 가게 ≥ 5(시·군·구 단위만) |

- 폐업 가게도 공개 조건을 채우면 페이지를 남기고 폐업 표시와 근처 근거 가게를 보인다. 근거 없는 인허가 식당은 페이지를 만들지 않는다.
- 공개하지 않는 자원은 공개 API에서 404다(존재 여부를 드러내지 않음).
- 요약은 사람이 쓰고 자동으로 만들지 않는다(Google 스팸 정책의 대량 콘텐츠 악용 기준).

**출력**: 공개 API의 `indexable` 필드와 `GET /v1/seo/sitemap-entries`. 화면은 `indexable = false`면 `<meta name="robots" content="noindex">`.

**시험 관점**: 조건 하나씩 빠질 때의 판정, 지역 페이지 5곳 경계값, 숨김 조치와 결합.

---

### F-08 지도 핀·목록·검색

**목적**: 지도 영역 안의 공개 가게를 빠르게 보이고(p95 500ms), 상호를 띄어쓰기·초성과 상관없이 찾는다. 관련 요구사항 영역: MAP, SEARCH.

**처리(지도 핀)**:

1. `bbox` 검증: 4개 수, 범위, 서 < 동, 남 < 북. 날짜 변경선을 넘는 영역은 Phase 1에서 받지 않는다(400).
2. 줌에 비해 영역이 너무 넓으면(예: 줌 10 미만에서 국토 전체를 넘는 범위) 400. 화면은 낮은 줌에서 시·도 단위 집계를 쓴다(4단계 화면 설계에서 확정).
3. 쿼리: `places.geom && ST_MakeEnvelope(:w,:s,:e,:n,4326)::geography` + F-07 공개 조건 + 필터. 근거 수(`visitCount`)를 함께 센다.
4. 1,000개를 넘으면 근거 수 내림차순으로 자르고 `truncated = true`.

**처리(목록 정렬)**:

| 정렬 | 규칙 |
| --- | --- |
| 근거 수 순(기본) | 사람이 확인한 공개 근거 수 내림차순 → 가장 최근 근거 공개 시각 내림차순 → `public_id`. 폐업 가게는 그 뒤(POL-DISP-06), 순위 제외 조치(`ranking_excluded`) 가게는 맨 뒤 |
| 가까운 순 | 기기에서 핀 결과로 계산한다(FR-MAP-04). 위치를 서버로 보내지 않는다([0031](../decisions/0031-public-read-api.md)) |

YouTube 조회수·구독자 수는 정렬에 쓰지 않는다(약관). 유튜버(사람) 순위는 만들지 않는다.

**처리(검색)**:

1. 검색어를 NFC로 바꾸고 `app.search_key`와 같은 규칙(소문자, 공백·기호 제거)으로 정규화한다.
2. 검색어가 모두 한글 초성(`ㄱ`~`ㅎ`)이면 `initials_key`, 아니면 `search_key`를 대상으로 한다.
3. 세 글자 이상: pg_trgm 유사도(`%` 연산자)와 부분 일치를 합쳐 `similarity()` 내림차순. 두 글자 이하: 앞부분 일치(`LIKE :q || '%'`)만.
4. 대상은 `places.name`과 `place_names`(별칭)이고, 같은 가게가 여러 번 맞으면 한 번만.
5. 출연자·채널은 이름 부분 일치.
6. 결과 0건이면 행동 로그에 `search_zero`로 남긴다(분석 화면의 0건 검색어).

**예외**: 검색어 0자·50자 초과 400, 잘못된 토큰 400 `INVALID_PAGE_TOKEN`.

**시험 관점**: 목록 결과와 지도 핀 결과가 같은 가게 집합(설계 문서 시험 항목), 초성 검색(`ㅇㅈㄹ` → 을지로), 띄어쓰기 다른 상호, 실행 계획에서 GIN·GiST 사용.

---

### F-09 영상 링크로 찾기

**목적**: 방금 본 영상의 그 집을 바로 찾게 한다(맛팔로우만의 입구). 관련 요구사항 영역: FIND.

**처리**: 화면 `/find?url=` → `GET /v1/media:lookup?url=` → F-01 해석 → `(platform_code, external_id)`로 찾기 → F-07 영상 페이지 공개 판정.

| 결과 | 화면 동작 |
| --- | --- |
| 공개 가게 1곳 | 바로 가게 페이지로 이동(장면 시각부터 재생) |
| 공개 가게 2곳 이상 | 영상 페이지(`/v/{publicId}`) |
| 등록되지 않음·공개 근거 없음(404) | "아직 정리하지 않은 영상이에요" + 영상 제보 버튼(문의 유형 `video_submission`, 링크 미리 채움) |
| 해석 불가(400 `UNSUPPORTED_URL`) | 지원하는 주소 형식 안내 |

**업무 규칙**: 찾기 페이지(`/find`)는 검색 노출에서 뺀다. 입력한 주소는 행동 로그에 플랫폼과 결과만 남기고 주소 전체는 남기지 않는다.

---

### F-10 영업 중 판정

**목적**: 지도 필터 "영업 중"과 가게 페이지의 오늘 영업시간을 가게 현지 시간으로 정확히 보인다. 관련 요구사항 영역: PLACE, MAP.

**알고리즘(`OpeningHours`, `domain`)**:

1. 지금 시각을 가게 시간대(`places.timezone`, Phase 1은 `Asia/Seoul`)의 `ZonedDateTime`으로 바꾼다. ISO 요일 `d`(1=월~7=일, Java `DayOfWeek`)와 시각 `t`.
2. 오늘(`d`) 행 중 `is_day_off = false`인 시간대마다: `closes_next_day = false`면 `opens_at <= t < closes_at`, `true`면 `t >= opens_at`이면 영업 중.
3. 어제(`d-1`, 월요일이면 7) 행 중 `closes_next_day = true`인 시간대에서 `t < closes_at`이면 영업 중(자정을 넘긴 영업).
4. 오늘 행이 없으면 "영업시간 정보 없음"(영업 중으로 보지 않음). 폐업(`status = 'closed'`)이면 항상 영업 중 아님.
5. 한 요일에 시간대가 여럿이면(브레이크 타임) 각각 판정한다.

화면 표시는 오늘 요일부터 7일을 차례로 보인다.

**시험 관점**: 자정 넘김(일요일 22:00~02:00을 월요일 01:00에 판정), 브레이크 타임, 휴무일, 정보 없음, 폐업.

---

### F-11 제보·문의 접수

**목적**: 로그인 없이 제보·문의를 받고, 유형별 기한 안에 처리한다. 관련 요구사항 영역: INQ, SEC.

**처리**:

1. 출처 확인(`Origin`·`Sec-Fetch-Site`) → 실패 403 `CSRF_INVALID`.
2. IP별 1분 요청 제한(서버 메모리, IP 저장 안 함) → 429.
3. 서비스 전체 한도: 최근 1시간 접수 건수(`inquiries.created_at`)를 DB에서 세어 한도(운영 설정 `rate_limits.inquiries_per_hour`, 시작값 60)를 넘으면 429. 인스턴스가 여러 개여도 같은 값을 본다.
4. 허니팟(`website`)에 값이 있거나 작성 시간이 3초 미만이면 저장하지 않고 202(봇에게 실패를 알리지 않음). 거른 수를 지표로 남긴다.
5. Bean Validation(API 명세서 8.4) → 400.
6. 금지어(`blocked_terms.kind = 'spam'`)가 본문에 있으면 저장하되 상태를 `rejected`, 메모에 "스팸 단어"를 남긴다(운영자가 목록에서 확인 가능). 회신 메일은 보내지 않는다.
7. 한 트랜잭션에서 `inquiries` 저장(`requester_type`, `type_code`, `due_on`, `reply_email_purge_on`) + 회신 이메일이 있으면 접수 확인 메일을 `mail_outbox`에 넣음.
8. 권리자 요청(`rights_holder`)과 노출 제외 요청은 운영자 두 명에게 바로 알림 메일, 나머지는 매일 요약 메일(F-13의 `daily_summary`).

**유형별 처리 기한(`due_on`, F-24로 계산)**: 유형 코드와 기한의 원본은 서비스 정책서 POL-INQ-03과 17장 "정책 숫자 모음"이다.

| `type_code` | 기한 | 처리 |
| --- | --- | --- |
| `info_error` | 3영업일 | 공식 홈페이지·SNS·인허가로 확인 뒤 수정. 요청자 확인 없음 |
| `link_error` | 1영업일 | 확인 즉시 근거 해제(F-03 `:unlink`) |
| `exclusion_request` | 5영업일 | F-06 단계별 조치 |
| `rights_holder` | 확인 즉시(1영업일) | 출연자 페이지를 검색에서 빼거나 내림. 가게 근거 문장은 사실 서술이라 유지 |
| `ad_inquiry` | 3영업일 | "Phase 1은 유료 노출을 하지 않음" 회신 |
| `video_submission` | 3영업일 | 대기열로 보냄(`:to-intake`) |
| `service_feedback` | 3영업일 | 확인 |
| `privacy_request` | 접수일부터 10일(달력 날짜) | F-12 |

**회신 이메일 파기**: `reply_email_purge_on` = 처리 완료일 + 보관 기간(서비스 정책서 POL-PRIV-04의 확정값 5일, 운영 설정 `retention.reply_email_days`). 처리 전에는 접수일 + 90일을 넣어 두고 처리 완료 때 다시 계산한다. 매일 정리 작업이 날짜가 지난 칸을 `NULL`로 만든다.

**예외**: 가게 관련 유형인데 가게가 없거나 비공개 → 400 `VALIDATION_FAILED`(`placeId`).

**시험 관점**: 출처 없는 요청 거부, 허니팟, 서비스 전체 한도 경계, 접수와 메일 요청이 같은 트랜잭션(메일 쓰기 실패 시 접수도 되돌림), 기한 계산.

---

### F-12 개인정보 요청 처리

**목적**: 열람·정정·삭제·처리정지 요청을 본인 확인 뒤 10일 안에 처리한다(개인정보보호법 제35조~제37조, 시행령 제41조). Phase 1의 정보주체는 문의자와 운영자다. 관련 요구사항 영역: PRIV.

**처리**:

1. 접수(F-11, `type_code = 'privacy_request'`, `privacy_kind`, `due_on` = 접수일 + 10일).
2. 본인 확인 메일: 서명 토큰(문의 번호 + 만료 24시간, HMAC-SHA256, 키는 Parameter Store)을 담은 링크(`/contact/verify?token=`)를 보낸다. 토큰을 DB에 저장하지 않는다.
3. 사용자가 링크를 열면 화면이 `POST /v1/privacy-verifications`로 토큰을 보내고, 서버가 서명·만료를 확인해 `verified_at`을 채운다.
4. 운영자 처리: 본인 확인 전에는 `done`으로 바꿀 수 없다(422 `PRIVACY_NOT_VERIFIED`). 열람 요청은 `:export`로 그 이메일과 관련된 문의 기록을 JSON으로 받아 운영자가 회신에 담아 보낸다(Phase 1은 내보내기 버킷 없이, [0033](../decisions/0033-inquiries-mail-and-events.md)). 사유 필수, 활동 기록 `action = 'export'`, `subject_user_id`(회원이면).
5. 삭제 요청: 해당 이메일의 `inquiries.reply_email`을 지우고(`NULL`), `mail_outbox`의 미발송 행을 지운다.
6. 대시보드는 기한까지 남은 날을 보이고, 기한을 넘긴 요청을 맨 위에 둔다.

**업무 규칙**: 요청 창구는 가입보다 어렵지 않게 둔다(로그인 없이). 운영자 화면에서 회신 이메일은 가려서 보이고, 원문 보기(`:reveal-email`)는 사유와 함께 활동 기록에 남긴다.

**시험 관점**: 만료·위조 토큰, 본인 확인 전 완료 막힘, 내보내기 사유 DB 제약(`admin_audit_logs_export_reason_check`).

---

### F-13 메일 발송(아웃박스)

**목적**: 업무 데이터와 메일 요청을 한 트랜잭션에 묶고, 메일 서비스(Amazon SES) 장애가 접수를 실패시키지 않게 한다. 관련 요구사항 영역: INQ, OPS.

**처리(쓰기)**: 서비스가 `mail_outbox`에 `template`(종류 코드), `to_email`, `payload`(본문 자리표시자 값만, 개인정보 최소), `status = 'queued'`, `next_attempt_at = now()`를 넣는다.

**처리(보내기 작업)**:

1. `select … where status = 'queued' and next_attempt_at <= now() order by next_attempt_at limit 50 for update skip locked`로 가져온다(작업이 겹쳐도 같은 메일을 두 번 보내지 않음).
2. 템플릿: `message_templates`에서 `code = template`, 언어, 게시된(`published_at is not null`) 가장 높은 판을 골라 `{{이름}}` 자리표시자를 HTML 이스케이프해 채운다. 쓴 판을 `template_id`에 남긴다.
3. Amazon SES로 보낸다(연결 2초·응답 5초).
4. 성공: `status = 'sent'`, `sent_at`, `purge_after = sent_at + 5일`(POL-PRIV-04).
5. 실패: `attempts + 1`, `next_attempt_at = now() + 2^attempts분`(최대 6시간), `last_error`(500자, 받는 주소 제외). `attempts`가 10에 닿으면 `failed`.
6. 정리: `purge_after`가 지난 행을 지운다.

**업무 규칙**: 새 계정의 SES는 확인한 주소에만 보낼 수 있으므로 운영 전에 프로덕션 접근을 요청한다(배포 가이드 4.7절). 발송 기록은 우리 표에 남긴다.

**시험 관점**: 재시도 간격, `skip locked` 동시성, 템플릿 판 선택, 자리표시자 이스케이프, SES 오류(가짜 서버).

---

### F-14 운영자 로그인과 세션

**목적**: 등록된 운영자만 소셜 로그인 + 패스키 2단계 인증으로 운영 API에 들어간다([0004](../decisions/0004-authentication.md)). 관련 요구사항 영역: AUTH, SEC.

**처리**:

1. Spring Security OAuth2 Client로 카카오·Google을 OIDC 공급자로 등록한다. `scope`는 `openid`뿐이고, 인가 요청에 `state`·`nonce`·PKCE(S256)를 붙이며, ID 토큰의 발급자를 설정 값과 비교한다(시작할 때 discovery를 부르지 않음, [0019](../decisions/0019-operator-login-and-session.md)).
2. 검증된 ID 토큰의 `(provider, subject)`로 `user_identities`(삭제 표시 없음)를 찾는다(`OperatorOidcUserService`). 없으면 로그인을 거부하고 행을 만들지 않는다(Phase 1 가입 차단). 있으면 `users.status = 'active'`와 활성 `admins` 행(`ends_at is null`)을 확인한다.
3. 세션 번호를 새로 만든다(세션 고정 방지). 세션에는 회원 번호와 인증 요소만 둔다. 역할·권한은 넣지 않는다.
4. `last_login_at`을 갱신하고 활동 기록에 `action = 'login'`(같은 트랜잭션). 클라이언트 IP를 읽지 못하면 로그인을 취소한다. 공급자의 접근 토큰은 저장하지 않는다. 요청마다 활성 운영자인지 DB에서 확인하고, 아니면 세션을 끝낸다.
5. 패스키: 패스키가 없으면 1단계 세션으로 첫 패스키를 등록하고(`POST /api/v1/admin/me/passkeys:createOptions` → `POST /api/v1/admin/me/passkeys`), 있으면 패스키로 인증한다(`POST /api/webauthn/authenticate/options` → `POST /api/login/webauthn`). 두 요소를 모두 거친 세션만 `/api/v1/admin/**`를 통과한다(Spring Security 7 `AuthorizationManagerFactories.multiFactor()`, `FactorGrantedAuthority`의 OAuth2 로그인 요소 + WebAuthn 요소). 예외는 `GET /admin/me`와 패스키 등록이다. 패스키는 1단계 운영자 본인의 것이어야 하고, 인증하면 세션 번호와 CSRF 토큰을 새로 만든다([0020](../decisions/0020-passkey-second-factor.md)).
6. 만료: 30분 유휴(`spring.session.timeout`), 12시간 절대(`matfollow.login.absolute-timeout`, 시작값). 절대 만료는 로그인 시각을 세션 속성에 두고 필터에서 확인한다. 만료된 세션 행은 Spring Session의 내장 정리 작업이 지운다. 만료된 세션은 읽을 때도 걸러진다.
7. 관리자 해제·탈퇴 때 그 사람의 세션을 모두 지운다(`auth.spring_session.principal_name` 기준). 그래서 `principal_name`은 회원 번호(`users.id`)로 둔다.
8. 로그아웃은 `POST /api/logout`(CSRF 필요), 세션 삭제와 쿠키 만료.

**첫 소유자**: 마이그레이션이 아닌 일회용 관리 명령(ECS 일회성 작업, `MATFOLLOW_COMMAND_NAME=bootstrap-owner`)으로 소유자 1명의 `users`·`user_identities`·`admins` 행을 넣는다. 공급자의 사용자 번호는 실행 때 환경 변수로만 받아 저장소·로그에 남지 않는다. 활성 소유자가 있으면 실패한다([0023](../decisions/0023-operator-admin-commands-and-passkey-reset.md)).

**패스키 초기화(POL-AUTH-06)**: 다른 소유자가 본인 확인 뒤 `POST /v1/admin/admins/{id}:resetPasskeys`(사유 필수)로, 소유자가 모두 로그인하지 못하면 관리 명령(`reset-passkeys`)으로 그 운영자의 패스키를 모두 지우고 세션을 끊는다. 활동 기록 `passkey_reset`을 남기고 운영 알림 받는 주소 모두에 알림 메일을 같은 트랜잭션에서 발송함에 넣는다. 받는 주소가 없으면 하지 않는다. 운영자는 다음 로그인 때 새 패스키를 등록한다.

**예외**: 등록되지 않은 계정 → 로그인 화면에 "등록된 운영자만 로그인할 수 있어요". 패스키 없는 세션으로 운영 API → 403 `MFA_REQUIRED`. 패스키 인증 실패 → 401 `PASSKEY_REJECTED`, 등록 실패 → 400 `PASSKEY_INVALID`, 마지막 패스키 해제 → 422 `LAST_PASSKEY_REQUIRED`.

**시험 관점**: 권한 시험표 4가지 사용자, 세션 고정, 해제 즉시 반영, 절대 만료, CSRF. 공급자는 시험 JVM 안의 가짜 OIDC 공급자(`FakeOidcProvider`)로, 패스키는 가짜 인증기(`FakePasskey`)로 실제 로그인 흐름을 거친다.

---

### F-15 역할·권한·관리자 지정

**목적**: 운영자가 늘어도 배포 없이 역할을 더하고, 권한은 서버가 요청마다 확인한다. 관련 요구사항 영역: ADMIN, SEC.

**처리**:

- 권한 판정: 메서드에 `@RequiresPermission(Permission.PLACE_EDIT)`를 붙인다. 이 주석은 `@PreAuthorize("@operatorPermissions.has('{value}')")`를 담은 메타 주석이다(Spring Security 메서드 보안). 판정 빈은 요청마다(요청 안에서는 한 번 캐시) 세션의 회원 번호로 활성 `admins` → `role_code` → `owner`면 모두 허용, 아니면 `role_permissions`에 그 권한이 있는지 본다([0021](../decisions/0021-operator-permission-checks.md)).
- 권한 목록은 코드의 열거형 하나가 원본이다. `role_permissions`에 저장하기 전에 코드에 없는 이름이면 400 `UNKNOWN_PERMISSION`.
- 운영자 등록(초대 링크, [0022](../decisions/0022-operator-invitation-links.md)): 소유자가 역할과 화면 이름을 정해 초대를 만든다(`admin_invitations`). 256비트 토큰은 응답에 한 번만 나가고 DB에는 SHA-256 해시만 둔다. 7일 만료, 1회용, 취소 가능. 받은 사람의 화면이 토큰을 `POST /v1/admin-invitations:claim`으로 확인하면 세션에 초대 번호가 담기고, 이어진 소셜 로그인 콜백에서 등록되지 않은 계정이면 초대를 잠그고 다시 확인한 뒤 한 트랜잭션에서 `users`(없으면)·`user_identities`(없으면)·`admins`(`starts_at = now()`, `granted_by` = 초대한 사람)를 넣고 초대를 받아들임으로 표시한다. 활동 기록은 초대한 사람 이름으로 `grant`. 초대가 쓸 수 없게 됐으면 아무 행도 만들지 않는다.
- 관리자 해제는 `ends_at`을 채우고 세션을 모두 지운다. 다시 초대하면 같은 회원에 새 행.
- 역할 바꾸기: 지금 행을 끝내고 새 역할로 새 행(이력을 남김).

**업무 규칙**:

- 마지막 활성 소유자는 해제하거나 다른 역할로 바꿀 수 없다(422 `LAST_OWNER_REQUIRED`). 동시에 두 소유자가 서로를 해제하는 경합을 막으려고 확인과 변경을 같은 트랜잭션에서 `owner` 역할 행을 잠그고(`select … from app.roles where code = 'owner' for update`) 한다.
- 기본 역할(`is_system = true`)은 지울 수 없고, `owner`의 권한은 코드가 정하므로 바꿀 수 없다(422 `SYSTEM_ROLE_IMMUTABLE`).
- 권한 변경은 활동 기록(`grant`·`revoke`)에 남기고 3년 보관한다.

- 쓰는 역할(끝나지 않은 지정, 대기 중인 초대)은 지울 수 없다(409 `STATE_CONFLICT`). 역할 삭제는 `deleted_at` 표시이고 권한 연결은 지운다.
- 초대 토큰은 틀렸거나, 쓰였거나, 취소·만료됐어도 같은 400 `INVITATION_INVALID`로 답한다(어느 쪽인지 알리지 않음).

**시험 관점**: 마지막 소유자 경합, 모르는 권한 이름, 권한 없는 메뉴의 API 직접 호출(403), 초대 1회용·만료·취소, 초대 확인과 로그인 사이 만료, 다른 출처의 초대 확인(403).

---

### F-16 활동 기록·변경 이력·되돌리기

**목적**: 운영자의 모든 쓰기와 개인정보 조회를 고치기 전·후 값과 함께 남기고(안전성 확보조치 기준 접속기록), 이전 값으로 되돌린다. 관련 요구사항 영역: ADMIN, PRIV.

**처리**:

- 기록: 쓰기 서비스가 같은 트랜잭션에서 `admin_audit_logs`에 `occurred_at`, `admin_id`, `action`, `target_table`, `target_id`(공개 번호가 있으면 `public_id`, 없으면 내부 번호 문자열), `subject_user_id`(회원 개인정보를 다뤘으면), `client_ip`(클라이언트 IP 함수), `reason`, `detail`(`{ "before": {…}, "after": {…} }`, 바뀐 열만)을 넣는다. 업무 쓰기가 되돌려지면 기록도 함께 되돌려진다.
- `detail`에는 개인정보 값(이메일 등)을 넣지 않고 `"***"`로 가린다.
- 조회 기록: 개인정보가 있는 화면(문의 상세의 이메일 원문, 내보내기)은 조회도 `view`·`export`로 남긴다.
- 변경 이력 화면: `target_table`·`target_id`로 조회(`admin_audit_logs_target_table_target_id_idx`).
- 되돌리기(`:revert`): 그 기록의 `before` 값을 지금 행에 적용하는 새 변경이다. 지금 값이 그 기록의 `after`와 다르면(그 뒤에 또 바뀜) 409 `STATE_CONFLICT`로 막고 최신 이력부터 되돌리게 한다. 되돌리기도 새 활동 기록으로 남는다.
- 월 1회 점검: 소유자가 활동 기록 화면에서 점검하고, 점검한 사람과 날짜를 `action = 'audit_review'`로 남긴다.
- 내보내기는 사유가 있어야 된다(DB 제약 + 422 `EXPORT_REASON_REQUIRED`).

**시험 관점**: 수정·삭제 거부(트리거, 권한), 업무 실패 시 기록도 없음, 되돌리기 충돌.

---

### F-17 동시 수정 막기(ETag)

**목적**: 두 운영자가 같은 자원을 고칠 때 나중 저장이 먼저 저장을 덮어쓰지 않게 한다(RFC 9110). 관련 요구사항 영역: ADMIN.

**알고리즘**:

1. 기준 행(가게면 `places`, 콘텐츠면 `media_items`, 근거면 `visits`)의 `(id, updated_at)`으로 강한 ETag를 만든다: `"` + base64url(SHA-256(`표:id:updated_at 마이크로초`))의 앞 22자 + `"`.
2. 수정 요청의 `If-Match`가 없으면 428, 지금 값과 다르면 412.
3. 수정은 조건부 SQL로 한 번 더 막는다: `update … where id = #{id} and updated_at = #{expectedUpdatedAt}`. 바뀐 행이 0이면 412(확인과 수정 사이의 경합까지 막음).
4. 딸린 행(영업시간·링크·별칭·메뉴·출연자)을 고칠 때는 같은 트랜잭션에서 기준 행의 `updated_by`를 갱신해 `updated_at`이 바뀌게 한다. 그래야 가게 화면의 ETag 하나로 딸린 목록까지 지킨다.
5. 응답은 새 ETag를 준다.

**시험 관점**: 같은 ETag로 두 번 수정(두 번째 412), 딸린 행 수정 뒤 기준 ETag 변경, `If-Match` 없음 428.

---

### F-18 행동 로그 수집

**목적**: 성공 지표(가게 조회 대비 길찾기·예약 클릭, 2주 재방문, 들어온 길)를 개인을 알아볼 수 없게 잰다. 관련 요구사항 영역: EVT, PRIV.

**처리**:

1. 화면: 익명 ID(`crypto.randomUUID()`, 기기 저장소)를 만들고, 행동을 모아 10건마다 또는 페이지를 떠날 때(`visibilitychange`가 `hidden`) `sendBeacon`으로 보낸다.
2. 서버: 출처 확인 → 요청 제한 → 이벤트 종류·`props` 키를 허용 목록으로 거른다 → 한 요청 안에서 여러 줄을 한 번에 INSERT(MyBatis `foreach`). 서버 메모리에 모았다가 나중에 넣지 않는다.
3. 넣기 실패는 화면에 알리지 않고 실패 수를 지표로 남긴다.

**이벤트 종류(시작값)**: `page_view`, `place_view`, `video_play`, `directions_click`(`props.app`: `kakao_map`·`naver_map`·`tmap`), `booking_click`, `share_click`(`props.method`), `search`(`props.resultCount`, 검색어는 숫자 7자 이상 연속이면 가림), `search_zero`, `find_lookup`(`props.result`), `save_place`, `web_vitals`(`props.name`·`value`·`rating`).

**업무 규칙**: IP·위치·이메일·입력한 주소 전체를 남기지 않는다. `user_id`는 Phase 2 회원만. 원본은 14개월 뒤 지운다([데이터베이스 설계서](database-design.md) 10장).

**시험 관점**: 허용 목록 밖 키 버림, `text/plain` 본문, 20건 초과 거부.

---

### F-19 금지어 검사

**목적**: 출연자 이름을 추천·인증처럼 쓰지 않게 하고(부정경쟁방지법 위험), 스팸을 거른다. 관련 요구사항 영역: ADMIN, SEO.

**처리**: 운영자가 쓰는 화면 문구(근거 요약, 메뉴, 가게 별칭)를 저장하기 전에 `blocked_terms.kind = 'forbidden_phrase'` 목록과 비교한다. 비교는 양쪽을 `app.search_key`와 같은 규칙으로 정규화한 뒤 포함 여부로 한다(띄어쓰기로 피하는 것을 막음). 걸리면 422 `FORBIDDEN_PHRASE`와 걸린 표현. 스팸 단어는 F-11에서 쓴다. 목록은 요청마다 읽지 않고 1분 캐시한다.

**시험 관점**: 띄어쓰기·기호를 섞은 금지 표현, 삭제 표시한 금지어는 무시.

---

### F-20 점검 모드

**목적**: DB 작업이나 큰 장애 때 읽기만 열어 둔다. 관련 요구사항 영역: OPS.

**처리**: `site_settings`의 `maintenance` 값(`{ "enabled": true, "message": "…" }`)을 필터가 10초 캐시로 읽는다. 켜져 있으면 `GET`·`HEAD`가 아닌 `/api/v1/**` 요청(운영자의 점검 모드 끄기 요청 `PATCH /v1/admin/site-settings/maintenance`는 예외)에 503 `MAINTENANCE`와 `Retry-After`를 준다. 화면은 공개 설정의 안내 문구를 띠로 보인다.

**시험 관점**: 켜진 상태의 쓰기 503, 읽기 200, 끄기 요청 통과.

---

### F-21 근거 링크 점검

**목적**: 삭제·비공개된 근거 영상을 주 1회 찾아 알린다. 관련 요구사항 영역: DATA, OPS.

**처리**: 정기 작업(`job = 'link_check'`, 주 1회)이 공개 근거가 있는 콘텐츠를 차례로 확인해 `link_status`(`ok`·`private`·`removed`)와 `link_checked_at`을 갱신한다. 상태가 나빠진 콘텐츠는 대시보드 "링크 점검 실패"에 올리고, 가게의 공개 근거가 모두 나빠지면 F-06의 근거 소멸 자동 숨김을 만든다.

**남은 확인**: 확인 방법. YouTube Data API는 약관상 판정에 쓰지 않기로 했으므로, oEmbed 응답 코드(공개 404·비공개 401 등)를 쓸 수 있는지 이용 조건을 4단계 전에 확인한다. 확인 전에는 운영자가 대시보드에서 손으로 점검한다.

---

### F-22 판 관리(약관·메일 템플릿)와 휴지통

**목적**: 게시한 약관·처리방침·메일 템플릿을 고치지 않고 새 판으로 남겨 언제 무엇을 보였는지 증명한다. 실수로 지운 것을 되살린다. 관련 요구사항 영역: ADMIN, PRIV.

**처리(판)**:

- 새 판: 같은 `kind`·`lang`(템플릿은 `code`·`channel`·`lang`)의 가장 큰 `version` + 1로 초안을 만든다.
- 게시(`:publish`): `published_at`을 채운다. 약관·처리방침은 `effective_on`(시행일)이 필요하다. 게시한 판을 고치려 하면 422 `TEMPLATE_PUBLISHED`.
- 공개 API는 `published_at`이 있고 `effective_on <= 오늘`인 가장 높은 판을 준다. 시행 전 판은 "시행 예정" 공지로 따로 보인다.
- 템플릿은 미리보기(견본 값으로 채움)와 시험 발송(자기 이메일로)을 둔다.

**처리(휴지통)**: 삭제 표시(`deleted_at`)한 가게·콘텐츠·출연자·채널·프로그램과 해제(`unlinked`)한 근거를 모아 보인다. 되살리기는 `deleted_at`을 비운다. 부분 고유 인덱스 때문에 같은 값의 살아 있는 행이 있으면 409. 영구 삭제 버튼은 없다(법령상 파기는 별도 절차).

---

### F-23 기기 저장과 공유

**목적**: 로그인 없이 "가 볼 곳"·"다녀옴"을 저장하고, 가게·영상 링크를 공유한다. 관련 요구사항 영역: SAVE, SHARE.

**처리(기기 저장, 화면만)**: 브라우저 `localStorage`에 `{ version: 1, places: { [publicId]: { state: "want" | "visited", savedAt } } }`를 둔다. 서버로 보내지 않는다(행동 로그에 `save_place` 사건만). 가게가 비공개가 되면 목록에서 "볼 수 없는 가게"로 보인다. Phase 2 로그인 때 서버(`user_places`)로 옮길지 묻는다. 고른 길찾기 앱도 같은 저장소에 기억한다.

**처리(공유)**: Web Share API가 있으면 그것을, 없으면 카카오톡 공유 SDK 또는 주소 복사를 쓴다. 공유 미리보기 이미지는 가게 이름과 다녀간 유튜버 수로 서버가 만들고 YouTube 썸네일을 쓰지 않는다.

---

### F-24 영업일과 처리 기한 계산

**목적**: "3영업일" 같은 기한을 공휴일까지 반영해 계산한다. 관련 요구사항 영역: INQ, OPS.

**알고리즘**(영업일 정의는 서비스 정책서 POL-OPS-05의 확정값 "토·일·공휴일·대체공휴일 제외, 접수 다음 날부터 셈", 민법 제157조): 시작일(접수일, 서울 날짜)의 다음 날부터 하루씩 더하며 토·일과 공휴일을 건너뛰고 N번째 영업일을 기한으로 한다. 공휴일 목록은 운영 설정 `holidays`(연도별 날짜 배열)에서 읽는다. 해마다 12월에 다음 해 목록을 넣고, 출처는 공공데이터포털 "한국천문연구원 특일 정보"다. 대체공휴일·임시공휴일은 발표되면 운영자가 더한다. 개인정보 요청 10일은 달력 날짜로 세고, 마지막 날이 토·일·공휴일이면 다음 영업일로 미룬다(민법 제161조).

**시험 관점**: 금요일 접수 3영업일, 연휴, 연말을 넘는 기한.

## 4. 공통 예외 처리

| 상황 | 처리 |
| --- | --- |
| 입력 검증 실패 | 400 `VALIDATION_FAILED` + `errors[]`. 화면은 `code`로 칸 옆에 문구 |
| DB 고유 위반(SQLSTATE 23505) | 제약 이름 → 업무 코드 표로 바꿔 409. 표에 없으면 409 `ALREADY_EXISTS` + 오류 로그 |
| DB CHECK 위반(23514) | 제약 이름 → 업무 코드. 없으면 422 `BUSINESS_RULE_VIOLATION` + 오류 로그(서버 검증이 빠졌다는 신호) |
| DB 외래 키 위반(23503) | 참조 대상이 없으면 400, 참조되는 행을 지우려 하면 409 `STATE_CONFLICT` |
| 쌓기 전용 표 수정(23001) | 500 `INTERNAL` + 오류 로그(코드 결함) |
| DB 연결 대기 초과 | 503 `UNAVAILABLE` + `Retry-After: 5` |
| 외부 HTTP 시간 초과 | 사용자 요청이면 503, 정기 작업이면 재시도 |
| 예상하지 못한 예외 | 500 `INTERNAL`. 응답에 예외 내용을 넣지 않고 `traceId`만 |

예외 처리는 `@RestControllerAdvice` 하나(`shared`)에 모은다. 컨트롤러·서비스에서 `try/catch`로 응답을 직접 만들지 않는다.

## 5. 이 문서를 고치는 법

- 기능을 만드는 PR에서 해당 F 항목을 실제 구현과 맞춘다. 구현이 이 문서와 다르게 정했으면 이유를 PR 본문에 적고, 결정이면 결정 기록을 더한다.
- 새 기능은 F 번호를 이어 붙인다. 번호는 지우지 않고, 없앤 기능은 "폐기"로 표시한다.
