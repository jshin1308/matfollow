---
status: accepted
date: 2026-12-10
---

# 운영 API 식별자, 가용성 검사 대상, 배포된 API의 마이그레이션 끄기

## 맥락과 문제

오픈 전 점검에서 정하지 않은 것 세 가지가 남았다.

1. **운영 API의 식별자.** 설계 문서는 "주소의 식별자는 `public_id`만"이라고 했다. 하지만 근거(`visits`), 문의(`inquiries`), 대기열(`intake_queue`), 노출 조치(`place_restrictions`)에는 `public_id`가 없다(데이터베이스 설계서 12장 제안 9). 공개 주소가 없는 표이기 때문이다. 운영 화면(M4)이 이 표들을 가리킬 방법이 필요하다.
2. **외부 가용성 검사가 볼 API 주소.** Actuator는 밖에 열지 않는다([0011](0011-api-modules-and-operations-baseline.md)). 그래서 무엇을 검사할지 정해지지 않았다(배포 가이드 부록 B9).
3. **배포된 API의 마이그레이션.** 지금 API는 시작할 때 Flyway를 돌린다. 배포 설계는 `migrate` Job만 마이그레이션한다고 정했다(배포 가이드 부록 B3, 7.2절).

## 결정

### 1. 식별자: 공개 API는 `public_id`만, 운영 API는 `public_id`가 없는 표에 한해 내부 번호를 문자열로

- **공개 API:** `public_id`만 쓰고 내부 번호(bigint)는 응답에 넣지 않는다. 내부 번호가 밖에 나가면 규모가 드러나고, 번호를 차례로 넣어 보는 열거 공격에 쓰일 수 있다.
- **운영 API, `public_id`가 있는 표(가게·콘텐츠·출연자):** 그대로 `public_id`를 쓴다. 공개 화면과 운영 화면이 같은 주소를 가리켜 복사·붙여넣기가 맞아떨어진다.
- **운영 API, `public_id`가 없는 표:** 내부 번호를 쓴다. 이 표들은 공개 주소가 없으므로 `public_id`를 새로 만들 이유가 없다.
  - 열거 위험은 운영 API에서 생기지 않는다. 호출하는 사람이 2단계 인증을 거치고 권한 확인을 통과한 운영자뿐이고, 모든 접근이 활동 기록에 남는다.
  - 식별자를 숨기는 것만으로는 객체 단위 권한 문제(OWASP API Security Top 10 2023 API1: Broken Object Level Authorization)를 막지 못한다. 그래서 운영 API는 식별자 종류와 상관없이 객체마다 권한을 확인한다.
- **코드 표:** 코드가 식별자다(`/admin/roles/{code}`).
- **JSON 표기:** 내부 번호는 JSON에서 문자열로 준다(`"id": "1024"`).
  - [RFC 8259 6장](https://www.rfc-editor.org/rfc/rfc8259#section-6)은 IEEE 754 배정밀도 범위(±2^53 − 1)를 넘는 정수의 상호 운용을 보장하지 않는다. bigint는 이 범위를 넘을 수 있다.
  - Google [AIP-122](https://google.aip.dev/122)는 자원 ID를 문자열로 다루라고 권한다. Protocol Buffers의 JSON 매핑도 64비트 정수를 문자열로 쓴다.
  - 문자열로 두면 나중에 형식을 바꿔도 화면 타입이 깨지지 않는다.
  - 경로 변수도 문자열로 받고, 서버가 숫자인지 검사한다. 숫자가 아니면 400을 준다([0013](0013-api-conventions-and-errors.md)).

[API 명세서](../design/api-specification.md) 3.3절이 이 규칙을 따른다.

### 2. 가용성 검사 대상: `https://www.matfollow.com/api/v1/site-settings`

- **무엇을 보나:** 사용자가 실제로 지나는 길 전체를 본다. Firebase Hosting → Cloud Run(웹·API 사이드카) → Cloud SQL 순서다. 외부에서 사용자처럼 확인하는 블랙박스 검사(Google SRE "Monitoring Distributed Systems")에 해당한다.
  - 이 API는 DB를 읽는다. 그래서 DB 연결이 끊겨도 실패로 잡힌다.
  - 인증이 없고 개인정보도 없어 검사 요청이 기록·권한에 영향을 주지 않는다.
- **조건:** 공식 문서([Create public uptime checks](https://cloud.google.com/monitoring/uptime-checks))를 따른다.
  - 세 개 이상의 검사 지점(checker)에서 1분 간격으로 검사한다.
  - 응답 본문에 `"maintenance"`가 있는지 확인한다. 200이지만 다른 페이지(예: Hosting 오류 페이지)가 오면 실패로 잡기 위해서다.
  - 화면 첫 페이지(`/`)도 같은 방식으로 따로 검사한다.
- **한계:** 이 응답은 CDN이 최대 5분(`s-maxage=300`) 캐시한다([0013](0013-api-conventions-and-errors.md)). 그래서 원본이 멈춰도 알아채는 데 최대 5분 늦을 수 있다.
  - 그 사이는 Cloud Run 요청 지표의 5xx 급증 알림이 받친다(운영 매뉴얼 4.2절).
  - 캐시를 피하려고 공개용 상태 확인 API를 따로 두는 안은 택하지 않았다. 캐시하지 않는 공개 주소가 하나 더 생기면 요청을 대량으로 보내 원본에 부하를 줄 수 있는 표면이 늘어나는데, 그 대가로 얻는 것은 최대 5분 단축뿐이다.
- 검사와 알림 정책은 M6에서 `infra/monitoring/`에 만든다.

### 3. 배포된 API는 시작할 때 마이그레이션하지 않는다

- `application-prod.yml`·`application-preview.yml`에 `spring.flyway.enabled: false`를 둔다. 마이그레이션은 배포 워크플로가 트래픽을 옮기기 전에 실행하는 `migrate` Job만 한다(배포 가이드 7.1·7.2절).
  - 이유 1: Cloud Run은 인스턴스를 여러 대 동시에 띄운다. 시작할 때마다 마이그레이션하면 여러 인스턴스가 같은 마이그레이션을 두고 경쟁하고, 시작 시간도 길어진다.
  - 이유 2: API 실행 역할은 표를 만들 권한이 없다([0008](0008-database-roles-and-local-db.md)). 켜 두면 첫 시작이 실패한다.
  - 이유 3: 마이그레이션 실패를 트래픽 전환 전에 멈추게 할 수 있다.
- `migrate` Job을 `api` 이미지로 돌리면, 그 Job에만 환경 변수 `SPRING_FLYWAY_ENABLED=true`를 넣는다. Spring Boot의 외부 설정 우선순위에서 환경 변수가 프로필 파일보다 앞선다. 다만 Job을 `api` 이미지로 돌릴지 Flyway 전용 실행으로 돌릴지는 M6에서 정한다(배포 가이드 4.5절).
- 로컬(`local` 프로필)과 시험은 지금처럼 시작할 때 마이그레이션한다.

## 결과

- 좋은 점:
  - 운영 화면이 모든 표를 같은 규칙으로 가리킨다.
  - 가용성 검사가 사용자 경로와 DB까지 확인한다.
  - 배포 중 마이그레이션 경쟁이 없다.
- 나쁜 점:
  - 가용성 검사는 캐시 때문에 최대 5분 늦게 알아챌 수 있다.
  - `migrate` Job 설정에 환경 변수 하나를 잊으면 마이그레이션이 돌지 않는다. 다만 배포 워크플로가 Job 결과를 확인하므로 조용히 넘어가지는 않는다.

## 확인 방법

- `ProfileConfigTests#deployedApiDoesNotMigrateOnStartup`: preview·prod 프로필의 `spring.flyway.enabled`가 `false`인지 확인한다.
- 식별자 규칙은 M4 운영 API를 만들 때 계약 시험(OpenAPI의 `id` 타입이 `string`)으로 확인한다.
- 가용성 검사는 M6에서 만든 뒤 분기 알림 시험(운영 매뉴얼 8.4절)으로 확인한다.
