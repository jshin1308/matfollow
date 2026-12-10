---
status: accepted
date: 2026-12-10
---

# 운영 API 권한 검사: 메서드 보안 주석, 요청마다 DB, 시험표로 빠짐 막기

## 맥락과 문제

F-15와 FR-AUTH-04는 "권한은 서버가 요청마다 DB로 확인한다", API 명세서 7장은 "모든 운영 API를 역할별 사용자로 불러 보는 권한 시험표가 CI에서 돈다"고 정했다. 개발 1단계 M4 PR C1에서 첫 권한 검사 운영 API(관리자 목록·해제, 권한 목록)를 만들면서 검사 방식, 빠짐을 막는 방법, 관리자 수정의 낙관적 잠금, 기본 운영자 역할의 권한을 정해야 했다. 기준은 Spring Security 7.2 참조 문서(Method Security, Templating Meta-Annotation Expressions), Spring Session 참조 문서(`FindByIndexNameSessionRepository`), RFC 9110 13.1.1(`If-Match`), Google AIP-154(etag), OWASP Authorization Cheat Sheet다.

## 결정

- 운영 API 메서드에 `@RequiresPermission(Permission.X)`를 붙인다. 이 주석은 `@PreAuthorize("@operatorPermissions.has('{value}')")`를 담은 메타 주석이고, Spring Security의 `AnnotationTemplateExpressionDefaults`가 `{value}`를 채운다. 문자열 SpEL을 API마다 쓰지 않아 권한 이름 오타가 컴파일 오류가 된다.
- 판정은 요청마다 활성 운영자를 확인하는 필터([0019](0019-operator-login-and-session.md))가 DB에서 읽은 권한 목록으로 한다. 요청 안에서는 한 번만 읽고, 세션에는 권한을 넣지 않는다. 소유자는 코드의 모든 권한을 갖는다. 권한이 없으면 403 `PERMISSION_DENIED`다.
- 빠짐은 시험 둘로 막는다.
  - `AdminEndpointInventoryTests`: `/api/{version}/admin/**`의 모든 핸들러에 주석이 있어야 한다. 예외는 본인 것만 다루는 내 정보·내 패스키뿐이다.
  - `AdminPermissionMatrixTests`: 시험표(API, 견본 요청, 권한)가 핸들러의 주석과 정확히 같아야 한다. 각 줄을 비회원(401, 쓰기는 CSRF 403), 2단계 전 운영자(403 `MFA_REQUIRED`), 권한 없는 운영자(403 `PERMISSION_DENIED`), 그 권한만 가진 운영자(401·403이 아님)로 부른다. 새 운영 API는 표에 한 줄을 더해야 CI가 통과한다.
- 메서드 보안은 요청 본문과 경로 값을 읽은 뒤에 돈다. 그래서 형식이 틀린 요청은 권한이 없어도 400을 받을 수 있다. 400은 검증 규칙만 드러내고 자원이나 동작은 드러내지 않으므로 받아들인다. 시험표는 형식을 통과하는 견본 요청을 쓴다.
- 관리자 수정의 낙관적 잠금은 API 명세서 5장대로 강한 ETag와 `If-Match`다. ETag는 기준 행의 번호·`updated_at`·`ends_at`의 해시이고, 목록의 각 항목에 `etag` 필드로 준다(AIP-154). 없으면 428, 다르면 412. 확인은 행을 잠근 같은 트랜잭션에서 한다.
- 관리자 해제는 `ends_at`을 채우고 활동 기록(`revoke`)을 남긴 뒤, Spring Session의 `FindByIndexNameSessionRepository.findByPrincipalName`으로 그 사람의 세션을 모두 지운다. 마지막 활성 소유자는 해제할 수 없다(422 `LAST_OWNER_REQUIRED`). 동시에 두 소유자가 서로를 해제하지 못하게 `owner` 역할 행을 먼저 잠근다.
- 기본 역할 `operator`의 권한은 API 명세서 10장의 "운영자(기본 제안)" 열 21개로 확정해 마이그레이션(`V202612101610`)으로 넣는다. 일괄 등록·삭제 표시·개인정보 내보내기·활동 기록·정기 작업·시스템·설정·문서·템플릿·역할·관리자 관리는 소유자만 한다.

## 결과

- 좋은 점:
  - 권한 판단이 Spring Security 표준 메서드 보안이라 다른 개발자가 읽기 쉽다.
  - 권한을 빠뜨린 운영 API가 CI에서 바로 드러난다.
  - 해제하면 다음 요청을 기다리지 않고 세션이 사라진다.
- 나쁜 점:
  - 권한 없는 사용자도 형식 오류(400)는 먼저 볼 수 있다.
  - 시험표 줄을 손으로 더해야 한다. 대신 빠뜨리면 시험이 실패한다.

## 확인 방법

- `PermissionTests`: 권한 없음 403, 요청마다 DB에서 다시 읽음(TC-AUTH-009), 소유자 전체 허용, 기본 운영자 권한.
- `AdminEndpointInventoryTests`(TC-AUTH-014), `AdminPermissionMatrixTests`(TC-AUTH-013).
- `AdminsApiTests`: 목록과 etag, 해제와 세션 삭제·활동 기록, 428·412, 없는 지정 404. `AdminServiceTests`: 마지막 소유자 422(TC-AUTH-010).
