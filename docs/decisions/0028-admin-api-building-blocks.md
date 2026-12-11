---
status: accepted
date: 2026-12-11
---

# 운영 API 공통 부품: 권한·운영자·활동 기록은 공통 모듈에, 목록은 서명한 키셋 토큰으로

## 맥락과 문제

M4까지 운영 API는 운영 모듈(`operation`) 안에만 있었다. 가게(`place`)·콘텐츠(`content`) 모듈에 관리자 API를 만들려면 권한 주석, 지금 운영자, 활동 기록이 필요한데, 이것들이 운영 모듈 안쪽 패키지에 있어 다른 모듈이 쓰면 모듈 경계(0011)를 어긴다. 운영 모듈은 나중에 문의·노출 조치·대시보드에서 가게·콘텐츠를 읽어야 하므로, 가게·콘텐츠가 운영 모듈에 기대면 순환이 생긴다. 목록 API의 쪽 나누기(API 명세서 4.2, AIP-158)도 처음 만든다.

## 고려한 선택지

- 부품 위치: 운영 모듈의 공개 패키지로 열기 / 공통 모듈(`shared`)로 옮기기
- 쪽 나누기: 오프셋 / 키셋 + 서명 토큰

## 결정

- `Permission`·`RequiresPermission`은 `shared.security`, 활동 기록 쓰기(`AdminAuditLogMapper`, `AuditTrail`)는 `shared.audit`로 옮긴다. 운영 모듈의 로그인 필터가 요청마다 확인한 운영자를 `shared.security.AdminActor`(회원 번호, 공개 번호, 접속 IP)로 요청 속성에 넣고, 다른 모듈은 이것만 읽는다. 의존 방향은 `operation → content → place → shared`로 한 방향이다.
- 목록은 **키셋 쪽 나누기**다. `pageToken`은 "요청 조건 + 마지막 행 키"를 HMAC-SHA256으로 서명한 값(`shared.web.PageTokens`)이라 화면이 바꾸거나 다른 조건에 쓸 수 없고, 다르면 400 `INVALID_PAGE_TOKEN`이다. 서명 키는 프로세스마다 무작위라 비밀 값을 하나 더 두지 않는다. 서버를 다시 띄우면 토큰이 무효가 되고 화면은 첫 쪽부터 읽는다(Google AIP-158 "page tokens should be opaque").
- 고치기는 JSON Merge Patch(RFC 7396)를 `shared.web.MergePatch`로 읽는다. 모르는 필드·지울 수 없는 필드의 null은 400이고 글자는 NFC로 맞춘다.
- 공개 주소의 이름 부분은 `shared.text.Slugs`로 만든다(글자·숫자는 두고 나머지는 `-`).

### 결과

- 좋은 점: 모듈 경계 시험(`ModularityTests`)을 지키며 모든 모듈이 같은 권한 확인·활동 기록·목록 규칙을 쓴다.
- 나쁜 점: 서버를 다시 띄우면 열려 있던 목록의 다음 쪽 토큰이 무효가 된다(화면은 첫 쪽부터 다시).

### 확인 방법

- `ModularityTests`, `AdminPermissionMatrixTests`(새 운영 API마다 행 추가), `AdminPlacesApiTests`의 쪽 나누기 시험.
