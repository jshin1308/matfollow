# 배포 가이드 (Deployment Guide)

| 항목 | 내용 |
| --- | --- |
| 문서명 | 배포 가이드(Deployment Guide) |
| 버전 | 1.7(초안, 검토 중) |
| 작성일 | 2026-12-10 |
| 대상 독자 | 소유자(개발자), 앞으로 합류할 개발자 |
| 따르는 표준 | ISO/IEC/IEEE 12207 전이(Transition) 프로세스, ISO/IEC/IEEE 15289 정보 항목 공통 구성 |
| 관련 문서 | [운영 매뉴얼](operations-manual.md), [단계별 대응 안내서](../runbooks/README.md), [결정 기록](../decisions/README.md) |

## 1. 개요

### 1.1 목적

맛팔로우를 개발 환경에서 운영 환경으로 옮기는 방법을 정한다. 환경 구성, 환경 변수와 비밀 값, 빌드, 배포, 되돌리기, 처음 구축하는 순서를 다룬다. ISO/IEC/IEEE 12207의 전이 프로세스가 요구하는 "운영 환경 준비, 설치(배포), 설치 확인, 문제 시 복귀 방법"을 이 문서가 맡는다.

### 1.2 범위

| 포함 | 제외(다른 문서) |
| --- | --- |
| 로컬·CI·미리보기·운영 환경, Google Cloud 자원과 권한, 환경 변수와 비밀 값, 이미지 빌드, 배포 흐름, DB 마이그레이션 규칙, 되돌리기, 첫 구축 순서 | 감시·로그·장애 대응·백업과 복구·정기 점검([운영 매뉴얼](operations-manual.md)), 시스템 구조와 설계 근거(아키텍처 설계서), 시험 절차(테스트 계획서) |

### 1.3 근거와 우선순위

- 결정 기록 [0002](../decisions/0002-monorepo-and-stack.md)·[0003](../decisions/0003-database-and-data-access.md)·[0004](../decisions/0004-authentication.md)·[0005](../decisions/0005-hosting-on-google-cloud.md)·[0007](../decisions/0007-code-format-and-ci-gates.md)·[0008](../decisions/0008-database-roles-and-local-db.md)·[0010](../decisions/0010-phase1-schema-migration.md)
- 설계 문서 "맛팔로우 처음부터 다시 만들기 설계"(2026-12-10)의 "환경과 인프라"·"인증과 보안"·"관측과 운영" 장, 개발 1단계 구현 계획의 M6
- Google Cloud·Firebase·Mailgun 공식 문서([부록 A](#부록-a-공식-문서))

결정 기록과 이 문서가 어긋나면 결정 기록이 맞다. 이 문서는 결정을 다시 정하지 않고 실행 방법을 적는다.

### 1.4 구축 상태 표시

Google Cloud 인프라는 개발 1단계 M6에서 만든다. 그래서 모든 항목에 지금 상태를 붙인다.

| 표시 | 뜻 |
| --- | --- |
| **[구축됨]** | 저장소에 있고 지금 동작한다. 명령을 그대로 실행할 수 있다 |
| **[계획 M6]** | 설계와 결정 기록으로 정해졌고 M6에서 만든다. 이름·명령은 공식 문서로 확인한 예시이며, M6에서 `infra/`에 실제 파일이 생기면 이 문서를 그 파일 기준으로 고친다 |
| **[계획 이후]** | 개발 2단계 이후나 Phase 2(회원 기능을 열 때)에 만든다 |
| **[확인 필요]** | 공식 문서로 끝까지 확인하지 못해 M6에서 실제로 해 보고 정한다 |

### 1.5 용어

| 용어 | 뜻 |
| --- | --- |
| 리비전 | Cloud Run에 배포할 때마다 생기는 변경 불가능한 버전. 웹과 API 컨테이너가 한 리비전에 함께 들어간다 |
| 사이드카 | 같은 인스턴스 안에서 받는 컨테이너 옆에 도는 보조 컨테이너. 여기서는 Spring API |
| 태그 주소 | 특정 리비전에 트래픽 없이 붙이는 전용 주소. 연기 시험과 PR 미리보기에 쓴다 |
| 연기 시험 | 배포 직후 핵심 경로 몇 개가 동작하는지만 보는 짧은 확인(smoke test) |
| 마이그레이션 역할 / 실행 역할 | 표를 소유하고 스키마를 바꾸는 DB 역할 / API가 쓰는, 권한이 제한된 DB 역할([0008](../decisions/0008-database-roles-and-local-db.md)) |
| IAM DB 인증 | 비밀번호 대신 Google Cloud 계정으로 DB에 로그인하는 Cloud SQL 기능 |
| Direct VPC egress | Cloud Run이 커넥터 없이 VPC 서브넷에 직접 붙어 사설 IP로 나가는 방식 |
| Workload Identity Federation | GitHub Actions가 키 파일 없이 짧게 쓰는 토큰으로 Google Cloud에 인증하는 방식 |
| PITR | 시점 복구(Point-in-time recovery). 로그로 특정 시각의 DB를 되살린다 |

## 2. 전체 구성

```
사용자 브라우저
   │ HTTPS (www.matfollow.com)
   ▼
Firebase Hosting (전 세계 CDN, 무료 인증서, Cache-Control 기준 캐시)
   │ 모든 요청을 Cloud Run으로 넘김. 쿠키는 __session만 통과
   ▼
Cloud Run 서비스 (서울 asia-northeast3, 최소 1대·최대 4대)
 ┌─────────────── 한 인스턴스 ───────────────┐
 │ web: Nuxt 4 (요청을 받는 컨테이너)          │
 │   │ /api 요청은 그대로 넘김, 서버 렌더링 중에는 │
 │   ▼ http://127.0.0.1:8081/api            │
 │ api: Spring Boot 4.2 (사이드카, 127.0.0.1만) │
 └──────────────────┬────────────────────────┘
                    │ Direct VPC egress (사설 IP), IAM DB 인증
                    ▼
Cloud SQL for PostgreSQL 18 + PostGIS 3.6 (Enterprise, 서울, 사설 IP만)

Cloud Scheduler ──▶ Cloud Run Job (마이그레이션, 메일 발송, pg_dump 백업, 인허가 동기화)
Secret Manager (비밀 값) · Artifact Registry (이미지) · Cloud Storage (백업, 감사 로그, 지도 타일)
Cloud Logging · Error Reporting · Monitoring · Trace (관측)
Mailgun (메일 발송) · GitHub Actions (CI, 배포)
```

관리하는 곳은 Google Cloud, GitHub, Mailgun 세 곳이다([0005](../decisions/0005-hosting-on-google-cloud.md)). Vercel과 Supabase는 쓰지 않는다.

| 구성 요소 | 상태 | 근거·공식 문서 |
| --- | --- | --- |
| 모노레포(`api/`, `jobs/`, `web/`, `infra/`, `docs/`) | [구축됨] | [0002](../decisions/0002-monorepo-and-stack.md) |
| CI(형식·린트·타입·시험·비밀 값 검사) | [구축됨] | [`.github/workflows/ci.yml`](../../.github/workflows/ci.yml), [0007](../decisions/0007-code-format-and-ci-gates.md) |
| 로컬 DB(PostgreSQL 18 + PostGIS 3.6) | [구축됨] | [`compose.yaml`](../../compose.yaml), [0008](../decisions/0008-database-roles-and-local-db.md) |
| Flyway 마이그레이션(Phase 1 표 35개) | [구축됨] | [0010](../decisions/0010-phase1-schema-migration.md) |
| API 운영 기본기: `preview`·`prod` 프로필, 127.0.0.1 바인딩, Cloud Logging JSON 로그, W3C `traceparent` 추적, Actuator liveness·readiness | [구축됨] | [0011](../decisions/0011-api-modules-and-operations-baseline.md) |
| 컨테이너 이미지(`web`, `api`) | [구축됨] | 이 문서 6.2절, [0026](../decisions/0026-container-images.md) |
| 컨테이너 이미지(`jobs`) | [계획 M6] | 이 문서 6.2절 |
| Cloud Run 서비스, Job, Cloud SQL, Firebase Hosting | [계획 M6] | 이 문서 4장·7장 |
| 배포 워크플로(`deploy.yml`) | [계획 M6] | 이 문서 7장 |
| 가짜 OAuth2 공급자(로컬 로그인) | [계획 M4] | 개발 1단계 계획 M4 |

## 3. 환경

| 환경 | 웹 | API | DB | 상태 |
| --- | --- | --- | --- | --- |
| 로컬 | 개발자 PC(`npm run dev`) | 개발자 PC(`local` 프로필, 포트 8081) | Docker `postgis/postgis:18-3.6`(`compose.yaml`). 시험은 Testcontainers로 매번 새 DB | [구축됨] |
| CI | GitHub Actions(빌드만) | GitHub Actions(`./mvnw verify`) | Testcontainers, 로컬과 같은 이미지 | [구축됨] |
| 미리보기 | PR마다 Cloud Run 태그 리비전(웹·API가 한 리비전) | 같은 태그 주소의 `/api` | 운영 인스턴스 안의 별도 DB `matfollow_preview`와 별도 IAM 사용자 | [계획 M6] |
| 운영 | Firebase Hosting → Cloud Run 운영 서비스 | 같은 서비스의 Spring 사이드카 | Cloud SQL 운영 인스턴스의 `matfollow` DB | [계획 M6] |

Spring 프로필은 `local`·`preview`·`prod` 셋이다(설계 "저장소·개발 규칙"). 세 프로필 모두 저장소에 있다([구축됨], [0011](../decisions/0011-api-modules-and-operations-baseline.md)). `preview`·`prod`는 `server.address: 127.0.0.1`(사이드카)과 Cloud Logging JSON 로그를 켜고, Google Cloud 프로젝트 ID를 `GOOGLE_CLOUD_PROJECT`에서 읽는다. DB 접속과 Flyway 설정은 M6에서 더한다.

### 3.1 로컬 개발 환경 [구축됨]

필요한 것은 [README](../../README.md#시작하기)에 있다(Java 25, Node.js 24 LTS, Docker). 순서:

```bash
# 1) 로컬 DB를 띄운다(처음 한 번은 initdb 스크립트가 실행 역할 matfollow_app을 만든다)
docker compose up -d

# 2) API를 local 프로필로 실행한다(Flyway는 matfollow_owner, API는 matfollow_app으로 붙는다)
./mvnw -pl api spring-boot:run -Dspring-boot.run.profiles=local

# 3) 웹 개발 서버
cd web && npm ci && npm run dev
```

- DB를 따로 띄우지 않고 API만 확인할 때는 `./mvnw -pl api spring-boot:test-run`을 쓴다. Testcontainers가 같은 이미지로 DB를 띄운다.
- 로컬 DB를 처음부터 다시 만들려면 `docker compose down -v`로 볼륨까지 지운다. initdb 스크립트는 빈 볼륨에서만 실행되므로, 역할 스크립트를 바꾼 뒤에도 이렇게 해야 한다.
- 로컬 비밀번호(`matfollow_owner`, `matfollow_app`)는 컨테이너 밖에서 쓰지 않는 값이라 저장소에 둔다([0008](../decisions/0008-database-roles-and-local-db.md)). 로컬 DB는 `127.0.0.1:5432`에만 열린다.
- 웹·API까지 운영과 같은 컨테이너 이미지로 띄우려면 `docker compose --profile app up -d --build`를 쓰고 `http://localhost:3000`을 연다. API는 `local` 프로필로 Compose의 DB에 붙는다. 이미지 확인은 `infra/docker/smoke-test.sh`(CI와 같음)로 한다([0026](../decisions/0026-container-images.md)).
- 웹이 `/api`를 Spring으로 넘기는 프록시(Nitro `routeRules`)와 가짜 OAuth2 공급자는 M4·M5에서 붙는다. 그 전에는 웹과 API를 따로 확인한다.

## 4. Google Cloud 자원 [계획 M6]

### 4.1 프로젝트와 이름

최소 비용안은 Google Cloud 프로젝트 하나에 운영과 미리보기를 함께 둔다(미리보기는 DB와 IAM 사용자로 나눈다). 아래 이름은 이 문서의 기준 이름이며, M6에서 바꾸면 이 표를 함께 고친다.

| 자원 | 이름(예시) | 설정 |
| --- | --- | --- |
| 리전 | `asia-northeast3`(서울) | 모든 자원. Firebase Hosting만 전 세계 CDN |
| Cloud Run 서비스 | `matfollow` | 컨테이너 `web`(받는 컨테이너, 8080) + `api`(사이드카, 127.0.0.1:8081). 최소 1대, 최대 4대, 요청 기준 과금 |
| Cloud Run Job | `migrate`, `mail-dispatch`, `db-dump`(이후 `license-sync`, `tiles-build`) | 4.5절 |
| Cloud SQL 인스턴스 | `matfollow-db` | PostgreSQL 18 Enterprise, `db-g1-small`(필요 비용안은 전용 1 vCPU·3.75GiB), 사설 IP만 |
| DB | `matfollow`(운영), `matfollow_preview`(미리보기) | 앱 표는 `app` 스키마, 로그인 공식 표는 `auth` 스키마([0010](../decisions/0010-phase1-schema-migration.md)) |
| Artifact Registry | `asia-northeast3-docker.pkg.dev/<PROJECT_ID>/matfollow` | 이미지 `web`, `api`, `jobs`. 취약점 검사 켬, 오래된 이미지 정리 정책 |
| VPC·서브넷 | `matfollow-vpc` / `run-asia-northeast3` | Direct VPC egress용. 서브넷은 `/26` 이상(공식 최소 크기) |
| Cloud Storage | `<PROJECT_ID>-db-dumps`, `<PROJECT_ID>-audit-logs`, `<PROJECT_ID>-tiles` | 4.6절 |
| Firebase Hosting 사이트 | `matfollow` | 사용자 도메인 `www.matfollow.com`(apex `matfollow.com`은 www로 넘김) |

### 4.2 서비스 계정과 권한

기본 서비스 계정은 쓰지 않고, 조직 정책 `iam.automaticIamGrantsForDefaultServiceAccounts`로 자동 권한 부여를 끈다(설계 "인증과 보안"). 사람 계정은 모두 2단계 인증을 켠다.

| 서비스 계정 | 쓰는 곳 | 주는 권한(최소) |
| --- | --- | --- |
| `api` | Cloud Run 서비스 `matfollow` | 필요한 비밀만 `roles/secretmanager.secretAccessor`(비밀 단위), `roles/cloudsql.client`, `roles/cloudsql.instanceUser`, 로그·지표·추적 쓰기 |
| `jobs` | 마이그레이션 외의 Cloud Run Job | 필요한 비밀 읽기, `roles/cloudsql.client`, `roles/cloudsql.instanceUser`, 덤프·타일 버킷 쓰기만 |
| `deployer` | GitHub Actions(Workload Identity Federation) | Cloud Run 배포(`roles/run.developer`), Artifact Registry 쓰기, 실행용 서비스 계정에 대한 `roles/iam.serviceAccountUser`, Job 실행 |
| `migrator`(제안) | `migrate` Job | `roles/cloudsql.client`, `roles/cloudsql.instanceUser`. DB 안에서는 표 소유 역할 |

`migrator`는 설계의 세 계정에 없는 제안이다. 결정 기록 0008은 마이그레이션 역할을 "배포 서비스 계정의 IAM 사용자"로 적었는데, 그러면 `deployer`가 DB에 접속할 권한까지 갖고 Job도 `deployer`로 돌아야 한다. 배포 권한과 DB 소유 권한을 나누려면 별도 계정이 낫다. M6에서 정하고 결정 기록으로 남긴다([부록 B](#부록-b-문서화하면서-찾은-빈틈과-제안)).

### 4.3 Cloud SQL

| 설정 | 값 | 비고 |
| --- | --- | --- |
| 버전·에디션 | PostgreSQL 18, Enterprise | [0003](../decisions/0003-database-and-data-access.md) |
| 연결 | 공개 IP 끔, 사설 IP만. Cloud Run은 Direct VPC egress | 설계 "인증과 보안" |
| 인증 | IAM DB 인증(`cloudsql.iam_authentication=on`). 앱에 DB 비밀번호가 없다 | IAM 사용자 이름은 서비스 계정 이메일에서 `.gserviceaccount.com`을 뺀 `api@<PROJECT_ID>.iam` 꼴 |
| 감사 | `cloudsql.enable_pgaudit=on`(다시 시작 필요), 개발자 직접 접속 기록 | 운영 매뉴얼 9장 |
| 자동 백업 | 매일, 7개 보관(Cloud SQL 기본값이자 최솟값) | 백업 시작 시각은 서울 새벽(예: 03:00 KST) |
| 시점 복구(PITR) | 켬, 로그 7일 | Enterprise는 추가 요금 없이 7일까지 |
| 유지보수 창 | 일요일 새벽(예: 04:00 KST) | 설계에 없던 항목이라 더함. 오픈 직후 등 중요한 기간은 유지보수 거부 기간을 건다 |
| 삭제 방지 | 켬 | 설계에 없던 항목이라 더함. 실수로 인스턴스를 지우는 것을 막는다 |
| 확장 | `postgis`, `pg_trgm`(`app` 스키마, [0018](../decisions/0018-backup-scope-includes-passkeys.md)), `pg_cron`(만료 세션 정리: `delete from auth.spring_session where expiry_time < 지금 밀리초`) | `pg_cron`은 `cloudsql.enable_pg_cron` 플래그가 필요하다. 작업 등록은 Flyway가 아니라 `infra/` 스크립트로 한다(1단계 계획) |
| 최대 연결 | 공유 코어 50, 3.75GiB 100(기본값) | 연결 예산은 운영 매뉴얼 4.4절 |

DB 안의 역할([0008](../decisions/0008-database-roles-and-local-db.md)):

| 역할 | 로컬·시험 | 운영 |
| --- | --- | --- |
| 마이그레이션 역할(표 소유) | `matfollow_owner` | `migrator@<PROJECT_ID>.iam`(제안) 또는 `deployer@<PROJECT_ID>.iam` |
| 실행 역할(API) | `matfollow_app` | `api@<PROJECT_ID>.iam` |
| 정기 작업 역할 | (없음) | `jobs@<PROJECT_ID>.iam`. 필요한 표 권한은 2단계에서 마이그레이션으로 준다 |
| 미리보기 역할 | (없음) | 미리보기용 IAM 사용자. `matfollow_preview` DB에만 `CONNECT` |

운영에서 Flyway 자리표시자 `app_role`에는 IAM 사용자 이름을 **큰따옴표까지 포함해** 넣는다(예: `"api@<PROJECT_ID>.iam"`). 이름에 `@`와 `.`가 있어 따옴표 없이는 `grant ... to ${app_role}`가 문법 오류가 난다. 자리표시자는 글자 그대로 바뀌므로 마이그레이션 파일은 고치지 않아도 된다. PostgreSQL은 DB의 `CONNECT` 권한을 기본으로 `PUBLIC`에 주므로, 미리보기 사용자가 운영 DB에 붙지 못하게 `revoke connect on database matfollow from public`을 인스턴스 설정 스크립트에 넣는다.

### 4.4 Cloud Run 서비스

한 리비전에 두 컨테이너를 넣는다. Cloud Run은 인스턴스당 컨테이너를 10개까지 두고, 그중 하나만 요청을 받으며, 컨테이너끼리 localhost로 통신한다([Cloud Run 배포 문서](https://docs.cloud.google.com/run/docs/deploying)).

| 항목 | 값 | 이유 |
| --- | --- | --- |
| 받는 컨테이너 | `web`(Nuxt, 포트 8080) | 사용자 요청은 모두 Nuxt가 받고 `/api`는 Spring으로 넘긴다 |
| 사이드카 | `api`(Spring, `127.0.0.1:8081`) | 밖에서 Spring에 바로 닿지 않는다 |
| 시작 순서 | `web`은 `api`의 시작 검사가 통과한 뒤 뜬다 | 시작 순서는 시작 검사(startup probe)가 있어야 지켜진다 |
| 시작·활성 검사 | `api`: Actuator readiness·liveness. `web`: TCP 또는 HTTP | Actuator의 다른 엔드포인트는 밖에 열지 않는다 |
| 인스턴스 | 최소 1, 최대 4 | JVM 시작 시간 때문에 1대 상시. 최대 4 × Hikari 5 = DB 연결 20 |
| 과금 | 요청 기준 | 요청 밖 백그라운드 작업을 두지 않는다(정기 작업은 Job) |
| 수신 범위(ingress) | 전체 | Firebase Hosting이 동작하려면 '전체'여야 한다. 부하 분산기로 바꾸면 '내부 + 부하 분산기'로 좁힌다 |
| 요청 시간 제한 | 60초 이하 | Firebase Hosting이 60초에 끊는다. 오래 걸리는 일은 Job으로 돌린다 |
| 네트워크 | Direct VPC egress, `--vpc-egress=private-ranges-only` | 사설 IP로만 Cloud SQL에 붙고 외부 호출(Mailgun 등)은 인터넷으로 나간다 |
| 서비스 계정 | `api` | 4.2절 |

서비스 정의는 M6에서 `infra/cloud-run/service.yaml`로 저장소에 둔다(1단계 계획). 핵심 부분의 예시:

```yaml
# infra/cloud-run/service.yaml (예시, M6에서 확정)
apiVersion: serving.knative.dev/v1
kind: Service
metadata:
  name: matfollow
  annotations:
    run.googleapis.com/ingress: all
spec:
  template:
    metadata:
      annotations:
        autoscaling.knative.dev/minScale: '1'
        autoscaling.knative.dev/maxScale: '4'
        run.googleapis.com/container-dependencies: '{"web":["api"]}'
        run.googleapis.com/network-interfaces: '[{"network":"matfollow-vpc","subnetwork":"run-asia-northeast3"}]'
        run.googleapis.com/vpc-access-egress: private-ranges-only
    spec:
      serviceAccountName: api@PROJECT_ID.iam.gserviceaccount.com
      timeoutSeconds: 60
      containers:
        - name: web
          image: asia-northeast3-docker.pkg.dev/PROJECT_ID/matfollow/web:SHA
          ports:
            - containerPort: 8080
        - name: api
          image: asia-northeast3-docker.pkg.dev/PROJECT_ID/matfollow/api:SHA
          env:
            - name: SPRING_PROFILES_ACTIVE
              value: prod
          startupProbe:
            httpGet:
              path: /actuator/health/readiness
              port: 8081
```

[확인 필요] Spring을 `127.0.0.1`에만 바인딩했을 때 Cloud Run의 시작 검사가 사이드카에 닿는지는 공식 문서에 없다. M6에서 실제로 확인하고, 닿지 않으면 Actuator만 별도 관리 포트로 열거나 검사 방식을 바꾼다.

### 4.5 Cloud Run Job과 Cloud Scheduler

| Job | 하는 일 | 실행 | 상태 |
| --- | --- | --- | --- |
| `migrate` | Flyway 마이그레이션(`api` 이미지를 마이그레이션 모드로 실행하거나 Flyway 전용 실행) | 배포 워크플로가 실행하고 끝날 때까지 기다림 | [계획 M6] |
| `mail-dispatch` | `mail_outbox`의 대기 행을 Mailgun으로 보내고, 받는 주소를 보낸 뒤 5일 안에 지움(POL-PRIV-04) | Cloud Scheduler, 몇 분 간격(간격은 M6에서 정함) | [계획 M6] |
| `db-dump` | `pg_dump --format=custom --filter=infra/backup/pg-dump-filter.txt`로 `app`·`auth` 스키마와 확장을 덤프해 `<PROJECT_ID>-db-dumps` 버킷에 올림. 운영자 패스키는 담고, 로그인 세션 표는 구조만 담고 데이터는 뺀다([0018](../decisions/0018-backup-scope-includes-passkeys.md)) | Cloud Scheduler, 매일 04:30 KST | [계획 M6] |
| `operator-command` | 일회용 관리 명령. `api` 이미지를 `SPRING_MAIN_WEBAPPLICATIONTYPE=none`과 `MATFOLLOW_COMMAND_*`로 실행한다: 첫 소유자 만들기(`bootstrap-owner`), 패스키 초기화(`reset-passkeys`). 운영 매뉴얼 10.4절 절차대로 소유자가 손으로 실행하고, 끝나면 개인 식별 값 환경 변수를 지운다([0023](../decisions/0023-operator-admin-commands-and-passkey-reset.md)) | 손으로(`gcloud run jobs execute --update-env-vars`) | 코드 [구축됨], Job [계획 M6] |
| `license-sync` | 인허가 자료 적재·동기화, `sync_runs`에 결과 기록 | Cloud Scheduler, 매일 | [계획 이후] 2단계 |
| `tiles-build` | 영업 중인 전국 식당 PMTiles 생성 | Cloud Scheduler, 매일 | [계획 이후] Phase 2 |

- Job은 모두 서비스와 같은 VPC에 Direct VPC egress로 붙는다. 서브넷은 Job 한 개 작업당 IP 하나를 쓰고 끝난 뒤 7분 더 잡고 있으므로, 서비스와 함께 `/26` 이상이면 충분하다.
- Cloud Scheduler의 시간대는 `Asia/Seoul`로 둔다. DB에는 모두 UTC(`timestamptz`)로 저장한다.
- 재시도는 간격을 늘려 가며 3번까지다(설계 "용량과 복원력 기준").

### 4.6 Cloud Storage

| 버킷 | 담는 것 | 보관 |
| --- | --- | --- |
| `<PROJECT_ID>-db-dumps` | 매일 `pg_dump` 결과 | 일별 30일, 월별 12개월(수명 주기 규칙). 3-2-1 백업 원칙의 "다른 한 벌" |
| `<PROJECT_ID>-audit-logs` | Cloud Logging 싱크로 보낸 감사 로그(pgAudit, 관리 활동), `admin_audit_logs` 매일 백업 | 보존 잠금(Bucket Lock). 접속기록 2년 이상, 권한 기록 3년 |
| `<PROJECT_ID>-tiles` | PMTiles 지도 파일 | Phase 2. 공개 읽기, 부분 요청 지원 |

### 4.7 Firebase Hosting과 도메인

`firebase.json`은 M6에서 `infra/firebase/`에 둔다. 모든 요청을 Cloud Run 서비스로 넘기는 예시:

```json
{
  "hosting": {
    "site": "matfollow",
    "public": "public",
    "rewrites": [{ "source": "**", "run": { "serviceId": "matfollow", "region": "asia-northeast3" } }]
  }
}
```

- `region`을 빼면 `us-central1`로 간주하므로 반드시 적는다([Firebase Hosting 설정 문서](https://firebase.google.com/docs/hosting/full-config)).
- 운영 사이트에는 `pinTag`를 쓰지 않는다. Hosting 설정이 바뀔 때만 Hosting을 따로 배포하고, 평소 배포는 Cloud Run만 바꾼다.
- Firebase Hosting은 Cloud Run으로 넘길 때 `__session` 외의 쿠키를 지운다. 그래서 세션 쿠키 이름이 `__session`이다([0004](../decisions/0004-authentication.md)).
- 도메인은 국내 등록처에서 관리하고(세금계산서), Firebase가 안내하는 A·TXT 레코드를 등록처 DNS에 넣는다. 인증서는 Firebase가 자동 발급한다. 자동 갱신과 이전 잠금을 켠다.
- [확인 필요] 클라이언트 IP 헤더 `x-fah-client-ip`, `run.app` 기본 주소를 꺼도 Hosting이 동작하는지는 M6에서 실제 요청으로 확인한다(1단계 계획 M6-6).

### 4.8 메일(Mailgun) [계획 M6]

- 발신 도메인은 하나(무료 요금제 한도)다. 본 도메인의 평판과 나누기 위해 하위 도메인(예: `mg.matfollow.com`)을 발신 도메인으로 쓰기를 권한다.
- Mailgun 화면이 알려 주는 SPF(`v=spf1 include:mailgun.org ~all`), DKIM(TXT) 레코드를 등록처 DNS에 넣는다. 받는 메일이 필요 없으면 MX는 넣지 않아도 되고, 열람·클릭 추적을 쓰지 않으면 추적용 CNAME도 필요 없다([Mailgun 도메인 문서](https://documentation.mailgun.com/docs/mailgun/user-manual/domains/)).
- DMARC는 `_dmarc.matfollow.com`에 `v=DMARC1; p=none; rua=mailto:<보고 받을 주소>`로 시작해 보고서를 본 뒤 `quarantine`으로 올린다. Gmail은 모든 발신자에게 SPF 또는 DKIM과 TLS를 요구하고, 하루 5천 통 이상이면 SPF·DKIM·DMARC를 모두 요구한다([Gmail 발신자 가이드라인](https://support.google.com/mail/answer/81126)).
- API 키는 Secret Manager에 두고 `mail-dispatch` Job만 읽는다.

## 5. 환경 변수와 비밀 값

원칙(설계 "비밀 값", [CLAUDE.md](../../CLAUDE.md)):

- 비밀 값은 저장소에 두지 않는다. 운영 비밀은 Secret Manager에만 두고 Cloud Run이 환경 변수로 읽는다(`--set-secrets` 또는 서비스 YAML의 `secretKeyRef`). 버전은 `latest` 대신 번호로 고정해 배포 기록과 맞춘다.
- DB는 IAM 인증이라 비밀번호가 없다.
- 화면에 필요한 공개 값은 Cloud Run 환경 변수로 둔다.
- 로컬은 `.env`(커밋하지 않음)를 쓰고, [`.env.example`](../../.env.example)에 이름과 설명만 적는다.
- 앱 설정은 `matfollow.*` 하나의 `MatfollowProperties`로 묶어 시작할 때 검증한다. 값이 규칙에 맞지 않으면 앱이 뜨지 않는다([구축됨], [0011](../decisions/0011-api-modules-and-operations-baseline.md)).

아래 표는 지금까지의 설계로 정해진 값이다. 이름은 Spring Boot 환경 변수 바인딩 규칙(점은 `_`, 대시는 빼고 대문자)과 Nuxt `runtimeConfig` 규칙(`NUXT_`, 공개 값은 `NUXT_PUBLIC_`)을 따른다. 정확한 이름은 해당 마일스톤에서 코드와 함께 확정하고, 확정되면 이 표를 고친다.

### 5.1 API(`api` 컨테이너)

| 이름 | 예시·설명 | 비밀 | 환경 | 상태 |
| --- | --- | --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | `local` / `preview` / `prod` | 아니요 | 전체 | [구축됨] |
| `GOOGLE_CLOUD_PROJECT` | Google Cloud 프로젝트 ID. 로그를 Cloud Trace와 잇는 `matfollow.observability.gcp-project-id`에 들어간다. 비우면 잇지 않는다 | 아니요 | 운영·미리보기 | 설정 [구축됨], 값 [계획 M6] |
| `SPRING_HTTP_CLIENTS_CONNECTTIMEOUT` / `SPRING_HTTP_CLIENTS_READTIMEOUT` | 외부 HTTP 시간 제한(Spring Boot 표준 `spring.http.clients.*`). 기본 2초 / 5초(`application.yml`). 바꿀 때만 넣는다([0013](../decisions/0013-api-conventions-and-errors.md)) | 아니요 | 전체 | [구축됨] |
| `SPRING_DATASOURCE_URL` | 로컬: `jdbc:postgresql://localhost:5432/matfollow`(`application-local.yml`에 있음). 운영: `jdbc:postgresql:///matfollow?cloudSqlInstance=<PROJECT_ID>:asia-northeast3:matfollow-db&socketFactory=com.google.cloud.sql.postgres.SocketFactory&enableIamAuth=true` | 아니요 | 전체 | 로컬 [구축됨], 운영 [계획 M6] |
| `SPRING_DATASOURCE_USERNAME` | 로컬 `matfollow_app`, 운영 `api@<PROJECT_ID>.iam` | 아니요 | 전체 | 로컬 [구축됨], 운영 [계획 M6] |
| `SPRING_DATASOURCE_HIKARI_MAXIMUMPOOLSIZE` | `5`(최대 인스턴스 4 × 5 = 20) | 아니요 | 운영·미리보기 | [계획 M6] |
| `SPRING_FLYWAY_ENABLED` | 운영·미리보기 API는 `false`가 `application-prod.yml`·`application-preview.yml`에 이미 있어 넣지 않는다. `migrate` Job이 `api` 이미지로 돌면 이 Job에만 `true`를 넣는다 | 아니요 | `migrate` Job | 프로필 값 [구축됨], Job [계획 M6] |
| `SPRING_FLYWAY_PLACEHOLDERS_APP_ROLE` | 실행 역할 이름. 운영은 큰따옴표 포함 `"api@<PROJECT_ID>.iam"` | 아니요 | `migrate` Job | 로컬 [구축됨] `matfollow_app`, 운영 [계획 M6] |
| `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_KAKAO_CLIENTID` | 카카오 앱 REST API 키. 없으면 API가 시작하지 않는다 | 아니요 | 운영·미리보기 | 설정 [구축됨], 값 [계획 M6] |
| `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_KAKAO_CLIENTSECRET` | 카카오 클라이언트 시크릿(토큰 요청 본문으로 보냄, `client_secret_post`) | **예** | 운영·미리보기 | 설정 [구축됨], 값 [계획 M6] |
| `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_GOOGLE_CLIENTID` | Google OAuth 클라이언트 ID. 없으면 API가 시작하지 않는다 | 아니요 | 운영·미리보기 | 설정 [구축됨], 값 [계획 M6] |
| `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_GOOGLE_CLIENTSECRET` | Google OAuth 클라이언트 시크릿 | **예** | 운영·미리보기 | 설정 [구축됨], 값 [계획 M6] |
| `MATFOLLOW_LOGIN_BASEURL` | 로그인 콜백 주소의 앞부분. 운영은 `https://www.matfollow.com`이 `application-prod.yml`에 있어 넣지 않는다. 미리보기는 그 미리보기 주소를 넣는다(넣지 않으면 요청 주소) | 아니요 | 미리보기 | 설정 [구축됨], 미리보기 [계획 M6] |
| `MATFOLLOW_LOGIN_PASSKEY_RPID` | 패스키 신뢰 당사자 ID(RP ID). 운영 `matfollow.com`은 `application-prod.yml`에 있어 넣지 않는다. 미리보기는 그 미리보기 주소의 호스트를 넣는다(넣지 않으면 로컬 기본값 `localhost`라 패스키가 동작하지 않음). 바꾸면 이미 등록한 패스키를 쓸 수 없다([0020](../decisions/0020-passkey-second-factor.md)) | 아니요 | 미리보기 | 설정 [구축됨], 미리보기 [계획 M6] |
| `MATFOLLOW_WEB_ORIGINS` | 화면 출처(쉼표로 여럿). 로그인 없는 쓰기(운영자 초대 확인 등)는 이 출처에서 온 요청만 받고, 패스키 허용 출처의 기본값이다([0022](../decisions/0022-operator-invitation-links.md)). 운영 `https://www.matfollow.com`은 `application-prod.yml`에 있다. 미리보기는 그 미리보기 주소(`https://…web.app`)를 넣는다. 로컬 기본값은 `http://localhost:3000` | 아니요 | 미리보기 | 설정 [구축됨], 미리보기 [계획 M6] |
| `MATFOLLOW_COMMAND_NAME` | 일회용 관리 명령 이름(`bootstrap-owner`, `reset-passkeys`). 있으면 명령을 한 번 실행하고 끝난다. API 서비스에는 넣지 않는다 | 아니요 | `operator-command` Job | 코드 [구축됨], Job [계획 M6] |
| `MATFOLLOW_COMMAND_PROVIDER`, `MATFOLLOW_COMMAND_SUBJECT`, `MATFOLLOW_COMMAND_NICKNAME` | 첫 소유자의 공급자(`kakao`·`google`), 그 공급자의 사용자 번호(`sub`, 개인 식별 값), 화면 이름. 실행 때만 넣고 끝나면 지운다 | 아니요(개인 식별 값이라 저장소에 두지 않음) | `operator-command` Job | 코드 [구축됨], Job [계획 M6] |
| `MATFOLLOW_COMMAND_PUBLICID`, `MATFOLLOW_COMMAND_REASON` | 패스키를 초기화할 운영자의 공개 회원 번호와 사유(활동 기록) | 아니요 | `operator-command` Job | 코드 [구축됨], Job [계획 M6] |
| `MATFOLLOW_LOGIN_PASSKEY_ALLOWEDORIGINS` | 패스키를 받을 화면 주소(쉼표로 여럿). 넣지 않으면 `MATFOLLOW_WEB_ORIGINS`와 같다. 화면 출처와 다를 때만 넣는다 | 아니요 | (필요할 때) | 설정 [구축됨] |

운영자 로그인 설정([0019](../decisions/0019-operator-login-and-session.md)) [구축됨: 코드 / 계획 M6: 콘솔 등록]:

- 로그인 콜백 주소(카카오·Google 개발자 콘솔에 등록): 운영 `https://www.matfollow.com/api/login/oauth2/code/kakao`, `https://www.matfollow.com/api/login/oauth2/code/google`. Spring Security 기본 경로 앞에 `/api`를 붙여 Nuxt 프록시를 거친다(API 명세서 9.1).
- 요청하는 범위는 `openid`뿐이다. 카카오는 [내 애플리케이션] > [카카오 로그인]에서 OpenID Connect를 켜고, 동의 항목은 고르지 않는다. 클라이언트 시크릿은 켠다. Google은 OAuth 동의 화면에 추가 범위를 넣지 않는다.
- 발급자(`iss`)는 시작할 때 공급자에 묻지 않고 설정으로 확인한다: 카카오 `https://kauth.kakao.com`(`matfollow.login.issuer-uris.kakao`), Google은 Spring Security 기본값 `https://accounts.google.com`.
- 미리보기 주소는 태그 주소가 PR마다 달라 콘솔에 등록할 수 없으므로, 미리보기 로그인은 별도 OAuth 앱이나 가짜 공급자로 한다(M6에서 정함). 로컬은 `./mvnw -pl api spring-boot:test-run`이 시험용 가짜 OIDC 공급자와 함께 뜬다.
- 세션: `auth.spring_session`(Spring Session JDBC), 쿠키 `__session`(HttpOnly·Secure·SameSite=Lax), 30분 유휴(`spring.session.timeout`)·12시간 절대(`matfollow.login.absolute-timeout`). 만료 세션 행은 `pg_cron` 작업이 지우고(4.3절), API 안의 Spring Session 정리 작업은 끈다(`spring.session.jdbc.cleanup-cron: "-"`). 정리 작업이 아직 없어도 만료된 세션은 읽을 때 걸러진다.
- 패스키(2단계, [0020](../decisions/0020-passkey-second-factor.md)): 신뢰 당사자 ID는 운영 `matfollow.com`, 허용 출처는 `https://www.matfollow.com`이다. 패스키는 RP ID에 묶이므로 도메인을 바꾸면 운영자가 패스키를 다시 등록해야 한다. 저장은 `auth.user_entities`·`auth.user_credentials`(Spring Security 공식 표)이고, API 연결의 검색 경로에 `auth`를 더한다(`spring.datasource.hikari.data-source-properties.currentSchema: public,auth`, `application.yml`에 있어 넣지 않는다). 로컬은 `localhost`·`http://localhost:3000`.

### 5.2 웹(`web` 컨테이너)

| 이름 | 예시·설명 | 비밀 | 상태 |
| --- | --- | --- | --- |
| `PORT` / `HOST` | `8080` / `0.0.0.0`(Cloud Run이 `PORT`를 넣는다) | 아니요 | [계획 M6] |
| `NUXT_API_BASE` | 브라우저의 `/api/**` 요청을 넘길 Spring 주소. 기본 `http://127.0.0.1:8081/api`(같은 컨테이너의 API). 리다이렉트는 따라가지 않고 브라우저에 돌려준다([0024](../decisions/0024-admin-login-screens.md)) | 아니요 | 설정 [구축됨], 배포 [계획 M6] |
| `NUXT_PUBLIC_SITE_URL` | `https://www.matfollow.com`(canonical, JSON-LD) | 아니요 | [계획 M5] |

### 5.3 정기 작업(`jobs`)

| 이름 | 설명 | 비밀 | 상태 |
| --- | --- | --- | --- |
| `SPRING_DATASOURCE_URL` / `_USERNAME` | API와 같은 형식, 사용자는 `jobs@<PROJECT_ID>.iam` | 아니요 | [계획 M6] |
| `MAILGUN_API_KEY` | Mailgun 발송 키(`mail-dispatch`만) | **예** | [계획 M6] |
| `MAILGUN_DOMAIN` | 발신 도메인(예: `mg.matfollow.com`) | 아니요 | [계획 M6] |
| `DB_DUMP_BUCKET` | `<PROJECT_ID>-db-dumps` | 아니요 | [계획 M6] |
| (공공데이터포털 인증키) | 인허가 API 키. 이름은 2단계에서 정함 | **예** | [계획 이후] |

### 5.4 GitHub Actions

| 이름 | 종류 | 설명 | 상태 |
| --- | --- | --- | --- |
| `GCP_PROJECT_ID` | 저장소 변수(Variables) | 비밀이 아니다 | [계획 M6] |
| `GCP_WORKLOAD_IDENTITY_PROVIDER` | 저장소 변수 | `projects/<번호>/locations/global/workloadIdentityPools/github/providers/matfollow` | [계획 M6] |
| `GCP_DEPLOYER_SA` | 저장소 변수 | `deployer@<PROJECT_ID>.iam.gserviceaccount.com` | [계획 M6] |

키 파일(JSON)은 만들지 않는다. GitHub 저장소 비밀(Secrets)에 Google Cloud 자격을 넣지 않는다.

## 6. 빌드

### 6.1 지금 있는 빌드 [구축됨]

| 대상 | 명령 | 결과 |
| --- | --- | --- |
| API(+ jobs) | `./mvnw verify` | Spotless 형식 검사 → 컴파일 → Testcontainers 시험 → `api/target/*.jar` |
| 웹 | `cd web && npm ci && npm run build` | `web/.output/`(Nitro 서버, `node .output/server/index.mjs`로 실행) |

### 6.2 컨테이너 이미지 [구축됨: `web`·`api` / 계획 M6: `jobs`, 레지스트리]

| 이미지 | Dockerfile(빌드 맥락) | 기반 | 핵심 | 상태 |
| --- | --- | --- | --- | --- |
| `api` | `api/Dockerfile`(저장소 루트) | 빌드 `eclipse-temurin:25-jdk-noble`, 실행 `eclipse-temurin:25-jre-noble` | Maven Wrapper로 jar를 만들고 계층으로 풀어 담는다. 빌드 중 연습 실행으로 AOT 캐시(`app.aot`)를 만들고 `-XX:AOTCache`로 실행한다. UID 10001, 포트 8081, `-XX:MaxRAMPercentage=75`. 프로필과 접속 정보는 환경 변수로 받는다 | [구축됨] |
| `web` | `web/Dockerfile`(`web/`) | `node:24-trixie-slim`(`web/.nvmrc`와 같은 메이저) | `npm ci && nuxt build` 후 `.output/`만 담는다. `PORT=8080`, `HOST=0.0.0.0`, UID 1000 | [구축됨] |
| `jobs` | (M6) | Eclipse Temurin 25 JRE | 정기 작업. `db-dump`는 같은 메이저 버전의 `pg_dump`(PostgreSQL 18 클라이언트)가 필요하다 | [계획 M6] |

```bash
docker build -f api/Dockerfile -t matfollow-api .
docker build -t matfollow-web web
# 운영(Graviton)용: docker buildx build --platform linux/arm64 ...
```

규칙:

- 기반 이미지는 `태그@sha256:digest`로 고정하고 Dependabot `docker` 생태계(`/api`, `/web`)가 올린다. 모두 `linux/amd64`·`linux/arm64` 이미지다.
- 컨테이너는 root가 아닌 숫자 UID로 돈다. CI `컨테이너 이미지` 작업이 `infra/docker/smoke-test.sh`로 빌드·실행·root 여부를 확인한다([0026](../decisions/0026-container-images.md)).
- 태그는 Git 커밋 SHA. `latest`는 쓰지 않는다. [계획 M6]
- 바뀌지 않은 쪽은 직전 이미지를 그대로 쓴다(웹만 바뀐 PR도 API는 직전 이미지). [계획 M6]
- 빌드마다 SBOM을 만든다: API·jobs는 CycloneDX Maven 플러그인, 웹은 `npm sbom`. 이미지와 함께 보관한다(설계 "취약점 관리"). [계획 M6]
- 이미지 레지스트리의 취약점 검사를 켠다. [계획 M6]

## 7. 배포

### 7.1 배포 흐름 [계획 M6]

`main`에 PR을 합치면 GitHub Actions의 `deploy.yml`이 아래를 순서대로 한다. 어느 단계든 실패하면 거기서 멈추고, 운영 트래픽은 직전 리비전에 그대로 남는다.

```
1. CI 통과 확인(ci.yml의 "CI 통과")
2. Workload Identity Federation으로 Google Cloud 인증(키 파일 없음)
3. 바뀐 이미지 빌드 → Artifact Registry에 커밋 SHA 태그로 올림
4. migrate Job 실행(--wait). 앞으로 호환되는 추가형 마이그레이션만
5. 새 리비전을 트래픽 0%로 배포하고 태그 주소로 연기 시험
6. 트래픽 100% 전환
7. 배포 기록(리비전 이름, 커밋 SHA)을 작업 요약에 남김
```

명령 예시(공식 문서 기준, M6에서 `deploy.yml`에 맞춰 고친다):

```bash
# 4) 마이그레이션
gcloud run jobs execute migrate --region=asia-northeast3 --wait

# 5) 트래픽 없이 새 리비전 + 태그 주소(https://candidate---matfollow-<해시>.a.run.app)
#    컨테이너 수준이 아닌 옵션을 먼저, 컨테이너별 옵션을 뒤에 쓴다. 적지 않은 설정은 직전 리비전에서 이어받는다.
gcloud run deploy matfollow --region=asia-northeast3 --no-traffic --tag=candidate \
  --container=web --image=asia-northeast3-docker.pkg.dev/<PROJECT_ID>/matfollow/web:<SHA> \
  --container=api --image=asia-northeast3-docker.pkg.dev/<PROJECT_ID>/matfollow/api:<SHA>
curl -fsS https://candidate---matfollow-<해시>.a.run.app/   # 연기 시험

# 6) 전환
gcloud run services update-traffic matfollow --region=asia-northeast3 --to-latest
```

- 서비스 설정(검사, 시작 순서, 네트워크, 인스턴스 수)의 원본은 `infra/cloud-run/service.yaml`이다. 설정을 바꿀 때는 그 파일을 고치는 PR을 올리고, 평소 배포는 위처럼 이미지만 바꾼다.
- 연기 시험은 화면 첫 페이지와 공개 API `GET /api/v1/site-settings`가 200을 돌려주는지 본다. 이 API는 DB를 읽으므로 API와 DB 연결을 함께 확인한다. Actuator는 밖에 열지 않는다.
- 워크플로 권한: 배포 작업에만 `id-token: write`를 주고 나머지는 `contents: read`다. 외부 액션은 커밋 SHA로 고정한다([0007](../decisions/0007-code-format-and-ci-gates.md)).
- Workload Identity 공급자는 GitHub 발급자(`https://token.actions.githubusercontent.com/`)를 신뢰하되, 속성 조건으로 이 저장소만 받는다. 이름 기반 클레임(`repository`)은 이름이 다시 쓰일 수 있어 숫자 클레임(`repository_id`, `repository_owner_id`)으로 거는 것이 공식 권고다([Workload Identity Federation 문서](https://docs.cloud.google.com/iam/docs/workload-identity-federation-with-deployment-pipelines)). 운영 배포는 `refs/heads/main`에서만 허용한다.

### 7.2 DB 마이그레이션 규칙 [구축됨: 규칙 / 계획 M6: Job]

- 앞으로만 간다. 적용한 파일은 고치지 않는다([0003](../decisions/0003-database-and-data-access.md)).
- 배포 중에는 옛 리비전과 새 리비전이 잠시 함께 돈다. 그래서 마이그레이션은 옛 코드가 계속 돌 수 있는 추가형만 한다.
- 열·표를 지우거나 이름을 바꿀 때는 두 번의 배포로 나눈다: ① 새 열 추가 + 코드가 둘 다 읽음 → ② 옛 열 삭제.
- 새 표에는 실행 역할 권한을 같은 마이그레이션에서 준다([0008](../decisions/0008-database-roles-and-local-db.md)). 빠뜨리면 `AppRolePrivilegeTests`가 실패한다.
- 되돌리기는 새 마이그레이션으로만 한다. Flyway `undo`는 쓰지 않는다.
- 운영·미리보기 API는 시작할 때 Flyway를 돌리지 않는다(`prod`·`preview` 프로필의 `spring.flyway.enabled: false` [구축됨], `ProfileConfigTests`가 확인). 마이그레이션은 `migrate` Job만 한다. 실행 역할은 표를 만들 권한이 없어 어차피 실패한다([0017](../decisions/0017-admin-ids-uptime-target-and-deploy-migrations.md)).

### 7.3 PR 미리보기 [계획 M6]

설계는 PR마다 Cloud Run 태그 리비전(태그 `pr-<번호>`)을 만들고, 웹·API가 한 리비전이며, DB는 `matfollow_preview`를 쓴다고 정했다. 미리보기용 리비전은 환경 변수를 미리보기 DB와 미리보기 IAM 사용자로 바꿔 배포한다.

- 같은 저장소의 PR만 미리보기를 만든다(포크 PR에는 Google Cloud 자격이 가지 않는다).
- 닫힌 PR의 태그는 정리 작업이 지운다. Cloud Run 태그는 서비스당 1,000개, 리전당 2,000개까지다.
- Firebase Hosting 미리보기 채널은 `pinTag`로 그 PR의 리비전에 붙일 수 있다.
- [확인 필요] 미리보기 리비전이 운영 서비스 안에 있으면 운영과 같은 서비스 계정(`api`)으로 돌 수 있어, PR 코드가 운영 DB에 붙을 권한을 갖게 된다. M6에서 리비전마다 서비스 계정을 미리보기용으로 바꾸거나, 최소 인스턴스 0의 별도 미리보기 서비스로 나누는 안을 정한다([부록 B](#부록-b-문서화하면서-찾은-빈틈과-제안)).

## 8. 되돌리기 [계획 M6]

### 8.1 앱 되돌리기

웹과 API는 한 리비전이라 함께 되돌아간다. 이전 리비전으로 트래픽을 바로 돌리며, 새로 빌드하지 않아 몇 초 안에 끝난다.

```bash
gcloud run revisions list --service=matfollow --region=asia-northeast3
gcloud run services update-traffic matfollow --region=asia-northeast3 --to-revisions=<이전 리비전>=100
```

이 명령은 바로 적용되고 배포 검사를 다시 돌리지 않는다. 판단 기준과 확인 절차는 [되돌리기 안내서](../runbooks/rollback.md)에 있다.

### 8.2 DB 되돌리기

- 마이그레이션은 추가형만 하므로 앱을 되돌려도 DB는 그대로 둔다(7.2절).
- 스키마를 되돌려야 하면 새 마이그레이션으로 한다. 데이터를 되살려야 하면 [DB 복구 안내서](../runbooks/restore-database.md)를 쓴다.

### 8.3 Firebase Hosting 되돌리기

Hosting 설정을 바꾼 배포만 해당한다. Firebase 콘솔의 Hosting 출시 기록에서 이전 버전으로 롤백한다.

## 9. 처음 한 번 하는 일(구축 순서) [계획 M6]

사용자 작업(계정·결제·도메인)과 개발자 작업을 나눈다. 순서대로 하고, 끝나면 이 문서의 상태 표시를 [구축됨]으로 바꾼다.

1. **사용자**: Google Cloud 결제 프로필(비즈니스, 개인 사업자, 사업자등록번호), 프로젝트 생성, 예산 알림(50·90·100%). 모든 관리자 계정 2단계 인증.
2. **사용자**: 도메인 `matfollow.com`·`matfollow.kr` 등록(국내 등록처, 자동 갱신·이전 잠금).
3. 조직 정책으로 기본 서비스 계정 자동 권한 끄기, 서비스 계정 만들기(4.2절).
4. API 켜기(Cloud Run, Cloud SQL Admin, Artifact Registry, Secret Manager, Cloud Scheduler, Compute(VPC), IAM Credentials, Cloud Logging·Monitoring).
5. VPC와 서브넷(`/26` 이상), Cloud SQL 사설 연결 설정.
6. Cloud SQL 인스턴스(4.3절), DB 두 개, IAM DB 사용자, `revoke connect ... from public`, `pg_cron` 작업 등록.
7. Artifact Registry 저장소, 취약점 검사, 정리 정책.
8. Workload Identity 풀·공급자(속성 조건), `deployer` 권한, GitHub 저장소 변수.
9. Secret Manager에 비밀 넣기(M4의 OAuth, Mailgun).
10. 첫 배포: 이미지 → `migrate` → 서비스 생성(최소 1대) → 연기 시험.
11. Firebase 프로젝트 연결, Hosting 사이트, 사용자 도메인, 인증서 발급 확인.
12. Cloud Run Job과 Cloud Scheduler(4.5절), 버킷과 수명 주기·보존 잠금(4.6절), 로그 싱크.
13. 가용성 검사와 알림 정책([운영 매뉴얼 4장](operations-manual.md)).
14. **확인**: 되돌리기를 한 번 실제로 하고([되돌리기 안내서](../runbooks/rollback.md)), 백업 복원을 한 번 해 본다([DB 복구 안내서](../runbooks/restore-database.md)). M6 완료 기준이다.

## 부록 A. 공식 문서

| 주제 | 문서 |
| --- | --- |
| Cloud Run 여러 컨테이너(사이드카) | [Deploying services](https://docs.cloud.google.com/run/docs/deploying), [Configure containers](https://docs.cloud.google.com/run/docs/configuring/instances/containers) |
| 롤백·태그·점진 배포 | [Rollbacks, gradual rollouts, and traffic migration](https://docs.cloud.google.com/run/docs/rollouts-rollbacks-traffic-migration) |
| Direct VPC egress | [Direct VPC with a VPC network](https://docs.cloud.google.com/run/docs/configuring/vpc-direct-vpc) |
| Cloud Run 과금 방식 | [Billing settings](https://docs.cloud.google.com/run/docs/configuring/billing-settings) |
| Cloud SQL IAM DB 인증 | [Log in using IAM database authentication](https://docs.cloud.google.com/sql/docs/postgres/iam-logins) |
| Cloud SQL 백업·시점 복구 | [Backups overview](https://docs.cloud.google.com/sql/docs/postgres/backup-recovery/backups), [Perform PITR](https://docs.cloud.google.com/sql/docs/postgres/backup-recovery/pitr) |
| Cloud SQL 버전·확장 | [Database versions](https://docs.cloud.google.com/sql/docs/postgres/db-versions), [Extensions](https://docs.cloud.google.com/sql/docs/postgres/extensions) |
| Firebase Hosting + Cloud Run | [Serve dynamic content with Cloud Run](https://firebase.google.com/docs/hosting/cloud-run), [Configure Hosting behavior](https://firebase.google.com/docs/hosting/full-config), [Manage cache](https://firebase.google.com/docs/hosting/manage-cache) |
| GitHub Actions 인증 | [Workload Identity Federation with deployment pipelines](https://docs.cloud.google.com/iam/docs/workload-identity-federation-with-deployment-pipelines) |
| 메일 인증 | [Mailgun domains](https://documentation.mailgun.com/docs/mailgun/user-manual/domains/), [Gmail sender guidelines](https://support.google.com/mail/answer/81126) |

## 부록 B. 문서화하면서 찾은 빈틈과 제안

이 문서를 쓰면서 설계와 저장소에 아직 정해지지 않은 점을 찾았다. 코드·인프라 변경은 이 문서에서 하지 않고, M6(또는 해당 마일스톤)에서 정해 결정 기록으로 남긴다.

| 번호 | 빈틈 | 제안 | 정할 때 |
| --- | --- | --- | --- |
| B1 | 운영 IAM 사용자 이름(`api@<PROJECT_ID>.iam`)에 `@`·`.`가 있어 `grant ... to ${app_role}`가 따옴표 없이는 실패한다 | 운영 자리표시자 값을 큰따옴표 포함으로 넣는다(마이그레이션 파일은 그대로). `migrate` Job의 미리보기 DB 실행으로 확인 | M6 |
| B2 | 마이그레이션 역할이 `deployer`의 IAM 사용자이면 배포 계정이 DB 소유 권한까지 갖는다 | `migrator` 서비스 계정을 따로 두고 `migrate` Job만 그 계정으로 돌린다 | M6, 0008 보완 기록 |
| B3 | 지금 API는 시작할 때 Flyway를 돌린다(로컬은 의도대로). 운영은 Job이 마이그레이션한다 | **처리함.** `prod`·`preview` 프로필에 `spring.flyway.enabled: false`를 더했다([0017](../decisions/0017-admin-ids-uptime-target-and-deploy-migrations.md)). `migrate` Job의 실행 방식은 M6 | M6 |
| B4 | `preview`·`prod` 프로필에 `server.address: 127.0.0.1`이 들어갔다(PR 142). Cloud Run 시작 검사가 127.0.0.1에만 열린 사이드카에 닿는지는 공식 문서에 없다 | M6 첫 배포에서 확인하고, 닿지 않으면 Actuator만 관리 포트로 연다 | M6 |
| B5 | 미리보기 리비전이 운영 서비스 계정으로 돌면 PR 코드가 운영 DB 권한을 갖는다 | 미리보기용 서비스 계정을 리비전에 지정하거나 별도 미리보기 서비스(최소 0대)로 나눈다. 미리보기 사용자는 `matfollow_preview`에만 `CONNECT` | M6 |
| B6 | Cloud SQL이 사설 IP만이면 개발자 PC의 Cloud SQL Auth Proxy는 바로 닿지 않는다(공식 문서는 VPC 안 중계 VM + IAP 터널을 개발용으로 안내) | ① 가벼운 조회는 Cloud SQL Studio(IAM 인증), ② 그 외에는 IAP 터널 + 중계 VM을 필요할 때만 켬. Studio가 사설 IP 전용 인스턴스에서 되는지는 확인 필요 | M6 |
| B7 | 설계는 권한 변경 기록을 3년 보관한다고 했지만 관리 활동 감사 로그(`_Required` 버킷)는 400일, 데이터 접근 감사 로그(pgAudit 포함, `_Default`)는 30일만 보관된다 | 두 로그를 로그 싱크로 보존 잠금 버킷에 보낸다(운영 매뉴얼 9장) | M6 |
| B8 | 설계에 Cloud SQL 유지보수 창·삭제 방지·백업 시작 시각이 없다 | 4.3절 값으로 설정 | M6 |
| B9 | 외부 가용성 검사가 볼 "API 상태 확인" 주소가 정해지지 않았다(Actuator는 밖에 열지 않음) | **처리함.** 가용성 검사 대상은 `https://www.matfollow.com/api/v1/site-settings`(본문에 `"maintenance"` 포함 확인)로 정했다. 사용자가 지나는 길(Hosting → Cloud Run → DB)을 그대로 본다. CDN이 최대 5분 캐시하므로 알아채는 데 최대 5분 늦을 수 있다([0017](../decisions/0017-admin-ids-uptime-target-and-deploy-migrations.md)). 검사 자체는 M6에서 만든다 | M3·M6 |
| B10 | `mail-dispatch` 실행 간격이 없다. 권리자 요청은 "두 사람에게 바로 알림"이 기준이다 | 5분 간격으로 시작하고 비용·지연을 보고 조정 | M6 |
| B11 | Dependabot에 `docker` 생태계가 없다(지금은 Dockerfile이 없음) | Dockerfile을 더하는 PR에서 함께 더한다 | M6 |

## 부록 C. 변경 이력

| 버전 | 날짜 | 내용 | 작성 |
| --- | --- | --- | --- |
| 1.0 | 2026-12-10 | 처음 작성. 표준 구성(개요·범위·용어·변경 이력) 적용 | Claude(요청: Jiyoon) |
| 1.1 | 2026-12-10 | PR 142(프로필·로그·추적·상태 확인)를 [구축됨]으로 반영, 서비스 정책서 값(메일 주소 5일 파기) 반영 | Claude(요청: Jiyoon) |
| 1.2 | 2026-12-10 | 배포 프로필의 Flyway 끄기(B3)와 가용성 검사 대상(B9)을 반영, 외부 HTTP 시간 제한 환경 변수 이름을 Spring Boot 표준 이름으로 바로잡음 | Claude(요청: Jiyoon) |
| 1.3 | 2026-12-10 | `db-dump` 범위를 `infra/backup/pg-dump-filter.txt`로 정함(운영자 패스키·확장 포함, 결정 0018) | Claude(요청: Jiyoon) |
| 1.4 | 2026-12-10 | 운영자 로그인 설정을 반영(소셜 로그인 환경 변수 [구축됨], `MATFOLLOW_LOGIN_BASEURL`, 콜백 주소에 `/api`, 카카오·Google 콘솔 설정, 결정 0019) | Claude(요청: Jiyoon) |
| 1.5 | 2026-12-10 | 패스키 설정을 반영(`MATFOLLOW_LOGIN_PASSKEY_RPID`·`ALLOWEDORIGINS`, 결정 0020) | Claude(요청: Jiyoon) |
| 1.6 | 2026-12-10 | 화면 출처 `MATFOLLOW_WEB_ORIGINS`를 더하고 패스키 허용 출처의 기본값으로 함(결정 0022) | Claude(요청: Jiyoon) |
| 1.7 | 2026-12-10 | 일회용 관리 명령 Job `operator-command`와 `MATFOLLOW_COMMAND_*`를 더함(결정 0023) | Claude(요청: Jiyoon) |
| 1.8 | 2026-12-10 | 웹 `NUXT_API_BASE`를 [구축됨]으로(관리자 화면의 `/api` 프록시, 결정 0024) | Claude(요청: Jiyoon) |
| 1.9 | 2026-12-11 | 웹·API 컨테이너 이미지(`api/Dockerfile`, `web/Dockerfile`), Compose `app` 프로필, 이미지 연기 시험을 [구축됨]으로 반영(결정 0026) | Claude(요청: Jiyoon) |
