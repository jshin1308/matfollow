# 설계 문서

맛팔로우 Phase 1의 시스템·개발 설계 문서다. 구현을 시작하기 전에 읽고, 구현하며 함께 고친다.

| 문서 | 영문명 | 다루는 것 | 따르는 표준 |
| --- | --- | --- | --- |
| [아키텍처 설계서](architecture-description.md) | Software Architecture Description (SAD) | 이해관계자·관심사, 시스템 맥락, 컨테이너·배포 구성, 요청 흐름, 보안·용량·운영 | ISO/IEC/IEEE 42010 |
| [데이터베이스 설계서](database-design.md) | Database Design Specification | ERD, 표·열·타입·제약, 상태 값, 인덱스, 보관 기한 | — |
| [API 명세서](api-specification.md) | API Specification (OpenAPI 3.1) | 주소·버전, 요청·응답 형식, 오류 코드, 엔드포인트 색인, 권한 | OpenAPI 3.1, RFC 9457, Google AIP |
| [상세 설계서](software-design-description.md) | Software Design Description (SDD) | 기능별 처리 로직, 업무 규칙, 예외 처리 | IEEE 1016 |

## 원본의 우선순위

같은 사실이 여러 곳에 있으면 아래 순서로 앞의 것이 맞다. 어긋난 것을 찾으면 뒤의 것을 같은 PR에서 고친다.

1. 코드와 그 산출물: Flyway 마이그레이션(DB), 코드에서 생성한 OpenAPI 문서(API), 시험
2. 결정 기록 [`docs/decisions/`](../decisions/README.md)
3. 이 폴더의 설계 문서
4. 설계 문서 "맛팔로우 처음부터 다시 만들기 설계"(2026-12-10), 개발 1단계 구현 계획

이 폴더의 문서는 결정의 이유를 다시 쓰지 않고 결정 기록 번호를 가리킨다.

## 함께 읽는 문서

| 문서 | 위치 |
| --- | --- |
| 요구사항 명세서(SRS), 서비스 정책서, 서비스 기획서(PRD), 제품 백로그 | [`docs/planning/`](../planning/) |
| 용어집 | [`docs/glossary.md`](../glossary.md) |
| 결정 기록 | [`docs/decisions/`](../decisions/README.md) |

## 표기 규칙

- 문장은 한국어, 코드·표·열·경로 이름은 원래 표기 그대로 쓴다.
- 그림은 GitHub가 그리는 Mermaid로 쓴다.
- "제안"이라고 적은 값은 아직 코드나 결정 기록에 없는 것이다. 해당 마일스톤에서 확정하면 이 문서를 고친다.
