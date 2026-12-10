# 기획·요구사항 문서

맛팔로우가 무엇을, 왜, 어떤 규칙으로 만드는지 정리한 문서다. 기술 결정은 [결정 기록](../decisions/README.md)이 원본이고, 이 폴더의 문서는 그 번호를 가리킨다.

| 문서 | 영문명 | 내용 | 기준 |
| --- | --- | --- | --- |
| [서비스 기획서](product-requirements.md) | Product Requirements Document(PRD) | 서비스 목적, 배경, 타깃 사용자, 핵심 가치, 주요 기능, 성공 지표, 로드맵 | 업계 관행 |
| [요구사항 명세서](software-requirements-specification.md) | Software Requirements Specification(SRS) | 기능·비기능 요구사항, 우선순위, Phase 1 범위, 검증 방법 | ISO/IEC/IEEE 29148 |
| [서비스 정책서](service-policy.md) | Service Policy | 회원·인증·권한·콘텐츠·노출·문의·개인정보·결제·운영 정책 | 국내 관행 |
| [제품 백로그](product-backlog.md) | Product Backlog | 신규 아이디어, 기존 기능 개선, 기술 확인, 문서화 중 찾은 빈틈 | 스크럼 가이드 |
| [경쟁 서비스 분석](competitive-analysis.md) | Competitive Analysis | 직접·인접·해외 경쟁 서비스 비교, 법·약관 비교, 현재 결정 검토와 반영 제안 | 업계 관행 |

용어는 [용어집](../glossary.md)을 따른다.

## 번호 규칙

| 번호 | 뜻 | 원본 |
| --- | --- | --- |
| `FR-<영역>-NN` | 기능 요구사항 | 요구사항 명세서 |
| `NFR-<영역>-NN` | 비기능 요구사항 | 요구사항 명세서 |
| `POL-<영역>-NN` | 정책 | 서비스 정책서 |
| `IDEA-NNN` | 백로그 항목 | 제품 백로그 |

한 번 쓴 번호는 바꾸거나 다시 쓰지 않는다. 화면 설계·API 명세·테스트 케이스는 이 번호로 요구사항을 가리킨다.

## 고치는 방법

- 숫자 기준(기한·보관 기간·한도)은 서비스 정책서만 고치고, 다른 문서는 정책 번호를 가리킨다.
- 요구사항을 더하거나 바꾸면 요구사항 명세서의 요구사항 수(5.5절)와 추적표(5.2절)와 관련 테스트 케이스를 함께 고친다.
- 새 기술 결정이 들어가면 `docs/decisions/`에 결정 기록을 하나 더한다.
