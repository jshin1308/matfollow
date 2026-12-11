---
status: accepted
date: 2026-12-11
---

# 인허가 동기화와 대시보드: 공공데이터포털 쪽 넘김, DB가 좌표를 바꾸고, 대시보드는 읽기 전용 질의 하나

## 맥락과 문제

가게의 영업 여부는 인허가 자료가 기준이다(FR-DATA-01~04, POL-DATA). 2026년 1월 지방행정 인허가 데이터가 공공데이터포털의 행정안전부 업종별 조회서비스로 옮겨졌고([data.go.kr 15154916 일반음식점](https://www.data.go.kr/data/15154916/openapi.do), [휴게음식점 15154921](https://www.data.go.kr/data/15154921/openapi.do)), 원본은 2일 전 기준으로 매일 갱신된다. 좌표는 EPSG:5174(Bessel 중부원점 TM)다. 운영자는 몇 명뿐이라 매일 할 일과 서비스 수준을 한 화면과 한 통의 메일로 봐야 한다(FR-ADMIN-23, 운영 매뉴얼 3.2절).

## 고려한 선택지

- 첫 적재: 전체 파일 내려받아 넣기 / 같은 API로 쪽 넘김
- 매일 동기화: 날마다 전체 / `cond[DAT_UPDT_PNT::GTE]`로 바뀐 행만
- 좌표 변환: Java 라이브러리(proj4j 등) / PostGIS `ST_Transform`
- 연결된 가게의 상태 반영: 앱이 가게를 고침 / 상태 이력 한 줄을 넣고 기존 트리거가 가게 상태를 맞춤
- 대시보드 숫자: 모듈마다 세는 API를 두고 모음 / 운영 모듈의 읽기 전용 SQL 하나
- 실패 알림: CloudWatch 로그 지표만 / 앱이 운영 알림 메일(아웃박스)도 보냄

## 결정

- **원본은 하나, 쪽 넘김으로.** `DataGoKrLicenseSource`가 `GET {base}/{업종 경로}?serviceKey&pageNo&numOfRows=100&returnType=json`을 부른다. 첫 실행(성공 기록 없음)은 조건 없이 전체를, 그 뒤로는 지난 성공 시작 시각에서 3일을 겹친 시점 이후 바뀐 행만 받는다(원본이 2일 늦게 갱신되므로). 파일 적재 길을 따로 두지 않아 코드가 하나다. 다만 개발 계정의 하루 호출 한도로 전국 첫 적재가 하루에 안 끝날 수 있어, 운영 계정 한도 상향 신청을 수동 체크리스트에 둔다.
- **호출은 Spring Framework 7의 `RestClient`와 `RetryTemplate`.** 5xx·연결 오류·결과 코드 실패는 2초부터 두 배씩 3번 다시 한다([Spring Framework Resilience](https://docs.spring.io/spring-framework/reference/core/resilience.html)). 새 의존성은 없다. 실패 문장에서 인증키는 지운다.
- **쪽마다 트랜잭션.** 한 쪽은 `INSERT … ON CONFLICT (mgmt_no) DO UPDATE … WHERE source_updated_at 또는 is_open이 다를 때`로 넣고, PostgreSQL 18의 `RETURNING OLD/NEW`로 넣은 행·고친 행·폐업으로 바뀐 행을 한 번에 센다([PostgreSQL 18 RETURNING](https://www.postgresql.org/docs/18/dml-returning.html)). 같은 쪽에 같은 관리번호가 두 번 오면 뒤의 것만 쓴다. 중간에 끊겨도 받은 쪽은 남고, 다시 돌리면 같은 행은 건너뛴다(멱등).
- **좌표는 DB가 바꾼다.** `ST_Transform(ST_SetSRID(ST_MakePoint(x, y), 5174), 4326)::geography`. 원본 좌표가 0이거나 비면 좌표 없이 넣는다.
- **상태는 이력 한 줄.** 실행이 끝나면 이번에 받은 인허가와 연결된 가게 중 상태가 다른 곳에 `place_status_events`(출처 `license`, `sync_run_id`)를 넣고, 이미 있는 트리거가 가게 상태를 맞춘다. 폐업일은 원본 폐업일을 쓴다. 폐업 확인은 대시보드의 "폐업 확인할 가게"로 운영자가 본다.
- **연결 후보.** 직접 등록 가게와 `search_key`가 같고 50m 안인 새 인허가는 `place_license_candidates`에 후보로만 둔다(자동으로 합치지 않음). 운영자가 [인허가 연결 후보] 화면에서 연결하거나 아니라고 표시하고, 둘 다 활동 기록에 남는다.
- **실행.** API 안의 예약 작업이 매일 05:10(서울)에 돌고, 관리자 [정기 작업] 화면에서 지금 돌릴 수 있다(`job.run`, 202). `sync_runs`에 6시간 안의 `running`이 있으면 새 실행을 만들지 않는다(서버 한 대 기준, 키우면 ShedLock 검토 [0005](0005-hosting-on-aws.md)). 인증키가 없으면 매일 실행은 건너뛰고 지금 돌리기는 422다.
- **업종 경로는 설정.** 일반음식점 `general_restaurants`는 공식 페이지에서 확인했다. 휴게음식점·제과점의 경로는 공식 페이지에서 확인하지 못해 기본값(`rest_restaurants`, `bakeries`)을 두고 `MATFOLLOW_LICENSE_ENDPOINTS_*`로 바꿀 수 있게 했다. 필드 이름(`MNG_NO`, `BPLC_NM`, `SALS_STTS_CD` 등)은 업종 공통 표준을 따른다.
- **대시보드는 읽기 전용 SQL 하나.** 오늘 할 일 9개, 서비스 수준 4개, 성공 지표 2개를 운영 모듈의 `DashboardMapper` 한 질의로 센다. 공개 읽기 API([0031](0031-public-read-api.md))와 같이, 여러 모듈의 표를 읽기만 하고 쓰기는 표 주인 모듈만 한다. 운영 모듈은 의존 방향의 맨 위라 순환도 생기지 않는다. 표를 바꾸는 PR은 `DashboardMapper.xml`도 함께 본다(`AdminDashboardApiTests`가 깨져 알린다). 모듈마다 세는 API를 두면 같은 숫자를 위해 코드가 아홉 군데로 흩어진다.
- **알림은 메일 아웃박스로.** 동기화가 실패하면 `LicenseSyncFailed` 이벤트를 내고 운영 모듈이 `job_failed` 메일을 운영 알림 주소로 넣는다. 매일 08:00에는 `daily_summary`로 오늘 할 일 숫자를 보낸다. 메일 템플릿은 마이그레이션이 넣고 관리자가 고칠 수 있다.
- **노출 조치.** 종류(`ranking_excluded`·`reviews_closed`·`hidden`)와 사유(공통 코드 `restriction_reason`)를 서버가 확인하고, 숨김은 90일까지, 기간 없는 숨김은 `privacy`·`safety`·`legal`·`evidence_gone` 사유만 된다(422 `RESTRICTION_PERIOD_INVALID`). 사유 목록은 운영 코드라 공개 공통 코드 API로 내보내지 않고 조치 목록 응답에 함께 준다.

## 결과

- 공공데이터포털 인증키 한 개(`MATFOLLOW_LICENSE_SERVICE_KEY`)만 넣으면 돈다. 시험은 가짜 원본(`LicenseSyncTests`)과 `MockRestServiceServer`(`DataGoKrLicenseSourceTests`)로 실제 PostGIS 변환·멱등·상태 이력·후보·실패 알림을 확인한다.
- 원본 API 명세가 바뀌면 `DataGoKrLicenseSource` 한 곳만 고친다.
- 관리자 화면: 첫 화면 대시보드(ADM-01), 가게 상세의 [노출 조치] 탭, [인허가 연결 후보], [정기 작업](ADM-42).

## 이번에 넣지 않은 것

| 항목 | 이유 |
| --- | --- |
| 주소 좌표(juso)·지도 타일·링크 점검 작업 | Phase 2 범위. 작업 목록 화면과 `sync_runs`는 같은 모양으로 받을 수 있다 |
| 폐업 후보 확인 전용 화면 | 대시보드 숫자에서 가게 목록(폐업)으로 가서 상태 이력을 확인한다 |
| 리뷰 닫기 조치의 실제 효과 | 리뷰는 Phase 2. 조치는 저장만 된다 |
