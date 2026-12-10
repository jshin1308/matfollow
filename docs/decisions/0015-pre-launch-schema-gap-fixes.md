---
status: accepted
date: 2026-12-10
---

# 오픈 전 스키마 빈틈: 새 마이그레이션 하나로 고치고, 일부는 지금대로 둔다

## 맥락과 문제

[데이터베이스 설계서](../design/database-design.md) 12장, [UX 문서](../ux/README.md) 3장 제안(P1·P2·P11), [제품 백로그](../planning/product-backlog.md)(IDEA-035·IDEA-050)가 스키마와 설계·정책이 어긋나는 곳을 남겼다. 오픈 전에 고치지 않으면 다음 문제가 생긴다.

- 관리자 접속기록을 3년 보관 뒤 지울 길이 없다.
- 문의 본문을 언제 파기해야 하는지 기준이 되는 시각이 없다.
- 회신 이메일 동의를 증명할 수 없다.
- 구현자가 잘못된 표 설명을 따를 수 있다.

적용한 마이그레이션 파일은 고치지 않는다([0003](0003-database-and-data-access.md)). 그래서 모두 새 마이그레이션 `V202612101500__schema_gap_fixes.sql` 하나에서 바꾼다. 각 항목은 법령·공식 문서·업계 표준을 따른다(사용자 요청 "표준으로 부탁해").

## 결정

### 고친 것

| 항목 | 바꾼 것 | 근거 |
| --- | --- | --- |
| 관리자 접속기록 파기(12장 제안 3) | 트리거 함수 `admin_audit_logs_guard()`가 판단한다. UPDATE는 늘 거부한다(SQLSTATE 23001). DELETE는 `occurred_at < now() - interval '3 years'`인 행만 허용한다 | 개인정보 보호법 제21조는 보관 기간이 지나면 지체 없이 파기하라고 한다. 보관 기간 3년은 POL-AUTH-04·POL-PRIV-10이 정했다(개인정보의 안전성 확보조치 기준: 권한 기록 3년, 접속기록 2년 이상) |
| 문의 동의 시각(IDEA-035) | `inquiries.consented_at`을 더했다. `inquiries_reply_email_consent_check`: 회신 이메일이 있으면 동의 시각이 있어야 한다 | 개인정보 보호법 제15조 제1항 제1호(정보주체의 동의). 동의를 받았다는 것을 처리자가 증명해야 한다 |
| 문의 처리 완료 시각(12장 제안 10) | `inquiries.closed_at`을 더했다. `inquiries_closed_at_check`: `done`·`rejected`일 때만 값이 있다. 다시 열면 비운다 | POL-PRIV-04는 처리 완료일부터 5일 안에 파기한다(표준 개인정보 보호지침의 "지체 없이" 5일). `updated_at`은 메모를 고쳐도 바뀌어서 파기 기준으로 쓸 수 없다 |
| 출연자 노출 상태(UX P11) | `people.visibility`를 더했다. 값은 `public`(기본), `noindex`, `hidden`이고 `people_visibility_check`가 지킨다 | POL-NAME-07은 권리자 요청을 확인하면 바로 검색에서 빼거나 페이지를 내리게 한다. `noindex`는 Google 검색 센터의 [noindex 표준](https://developers.google.com/search/docs/crawling-indexing/block-indexing)이다. `hidden`은 공개 API에서 404를 준다 |
| 지금 유효한 노출 조치 조회(12장 제안 6) | `place_restrictions_place_id_ends_at_idx (place_id, ends_at)` | PostgreSQL 18 [CREATE INDEX](https://www.postgresql.org/docs/18/sql-createindex.html) 문서는 인덱스 정의와 `WHERE` 조건의 함수가 IMMUTABLE이어야 한다고 한다. 그래서 `now()`를 쓰는 부분 인덱스는 만들 수 없고, 복합 인덱스를 쓴다. 시험이 실행 계획에서 이 인덱스를 쓰는지 확인한다 |
| 행동 로그 표 설명(12장 제안 1, UX P1) | "API는 메모리 버퍼에 모아 몇 초마다 넣는다" → "화면이 모아 보낸 묶음을 그 요청 안에서 한 번에 넣는다" | Cloud Run 요청 기준 과금에서는 응답을 보낸 뒤 CPU가 배정되지 않는다([Cloud Run 결제 설정](https://cloud.google.com/run/docs/configuring/billing-settings)). 그래서 메모리에 모아 둔 버퍼는 사라질 수 있다. 설계 "용량과 복원력 기준"과 맞췄다 |
| 가게 마지막 확인일(UX P2) | `places.verified_at` 설명을 넓혔다: 모든 가게의 마지막 확인일이고, JSON-LD `dateModified`와 180일 재확인 기준에 쓴다 | FR-PLACE-06, FR-SEO-05 |
| 메일 받는 주소 보관(IDEA-050) | `mail_outbox.to_email` 설명의 "7일"을 "5일"로 고쳤다 | POL-PRIV-04. `purge_after`는 기본값이 없는 열이므로, 메일을 보내는 코드가 보낸 시각 + 5일로 채운다(그 기능의 PR에서) |

권한: 새 열은 표 단위 권한(`grant select, insert, update`)을 따라 실행 역할이 바로 쓸 수 있다. `AppRolePrivilegeTests`와 `SchemaGapFixTests`가 확인한다. 접속기록 삭제는 지금 실행 역할에 DELETE 권한이 없어서 할 수 없다. 정리 작업(M6)을 만들 때 그 작업의 역할에만 권한을 준다.

### 지금대로 둔 것

- **`visits_published_check`(12장 제안 2)**: 이 제약은 바꾸지 않는다. 7.1 상태도는 해제한 근거를 `unlinked → published`로 바로 다시 공개하고, 이때 `published_at`을 그대로 둔다. 그래서 "처음 공개한 시각"(새 영상 48시간 기준)이 사라지지 않는다. `draft`로 되돌리는 것은 아직 공개하지 않은 근거에만 쓴다.
- **`media_items`·`channels`의 고유 인덱스(12장 제안 4)**: 삭제 표시가 있는 표인데도 부분 고유 인덱스로 바꾸지 않는다. 규약에서 일부러 둔 예외로 정한다. 외부 번호(영상 ID, 채널 ID)가 같으면 같은 대상이므로, 새 행을 만들지 않고 지운 행을 되살린다. API는 409 `MEDIA_ALREADY_EXISTS`를 돌려주면서 되살릴지 묻는다.
- **로그인 공식 표 마이그레이션 주석의 결정 번호(12장 제안 7)**: 적용한 파일은 고치지 않으므로 그대로 둔다. 바른 번호는 이 문서와 설계서가 가리킨다([0010](0010-phase1-schema-migration.md)).

### 다른 곳에서 다루는 것

| 항목 | 다루는 곳 |
| --- | --- |
| 공통 코드 시드(12장 제안 5) | 다음 PR(공통 코드·사이트 설정) |
| 운영 API 식별자(12장 제안 9) | 그다음 PR의 결정 기록 |
| 일괄 등록 진행 상태(12장 제안 8) | 일괄 등록을 만들 때(3단계) |

## 결과

- 좋은 점:
  - 파기 의무(3년, 5일)를 DB가 기준 열과 트리거로 받쳐 준다.
  - 동의 없이 회신 이메일을 저장하는 버그는 DB가 막는다.
- 나쁜 점:
  - 문의 상태를 바꾸는 코드는 `closed_at`도 함께 채우거나 비워야 한다. 빠뜨리면 CHECK 위반이 나므로 바로 드러난다.
  - 정리 작업과 메일 발송 코드는 아직 없다(M6, 메일 기능 PR).

## 확인 방법

`SchemaGapFixTests`(15개)를 PostGIS 컨테이너에서 실행한다. 시험 목록은 [시험 명세서](../qa/test-case-specification.md) TC-DATA-070~082에 있다.

- 3년 지난 접속기록은 지워지고, 3년이 안 된 행은 지워지지 않는다. 오래된 행도 수정은 거부된다.
- 동의·완료 시각 CHECK가 지켜진다.
- `visibility`의 기본값과 허용 값이 맞다.
- 노출 조치 조회가 새 인덱스를 쓴다.
- 실행 역할이 새 열의 권한을 가진다.
- 표·열 설명이 설계·정책과 같다.

[데이터베이스 설계서](../design/database-design.md) 부록 A는 마이그레이션 10개를 적용한 DB의 카탈로그에서 다시 뽑았다.
