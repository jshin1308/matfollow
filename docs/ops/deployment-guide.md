# 배포 가이드 (Deployment Guide)

| 항목 | 내용 |
| --- | --- |
| 문서명 | 배포 가이드(Deployment Guide) |
| 버전 | 2.1(초안, 검토 중) |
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
| 로컬·CI·미리보기·운영 환경, AWS 자원과 권한, 환경 변수와 비밀 값, 이미지 빌드, 배포 흐름, DB 마이그레이션 규칙, 되돌리기, 첫 구축 순서 | 감시·로그·장애 대응·백업과 복구·정기 점검([운영 매뉴얼](operations-manual.md)), 시스템 구조와 설계 근거(아키텍처 설계서), 시험 절차(테스트 계획서) |

### 1.3 근거와 우선순위

- 결정 기록 [0002](../decisions/0002-monorepo-and-stack.md)·[0003](../decisions/0003-database-and-data-access.md)·[0004](../decisions/0004-authentication.md)·[0007](../decisions/0007-code-format-and-ci-gates.md)·[0008](../decisions/0008-database-roles-and-local-db.md)·[0010](../decisions/0010-phase1-schema-migration.md)·[0025](../decisions/0025-hosting-on-aws.md)(AWS 호스팅. [0005](../decisions/0005-hosting-on-google-cloud.md)를 대체)
- 설계 문서 "맛팔로우 처음부터 다시 만들기 설계"(2026-12-10)의 "환경과 인프라"·"인증과 보안"·"관측과 운영" 장, 개발 1단계 구현 계획의 M6
- AWS·Mailgun 공식 문서([부록 A](#부록-a-공식-문서))

결정 기록과 이 문서가 어긋나면 결정 기록이 맞다. 이 문서는 결정을 다시 정하지 않고 실행 방법을 적는다.

### 1.4 구축 상태 표시

AWS 인프라는 개발 1단계 M6에서 Terraform으로 만든다. 그래서 모든 항목에 지금 상태를 붙인다.

| 표시 | 뜻 |
| --- | --- |
| **[구축됨]** | 저장소에 있고 지금 동작한다. 명령을 그대로 실행할 수 있다 |
| **[계획 M6]** | 설계와 결정 기록으로 정해졌고 M6에서 만든다. 이름·명령은 공식 문서로 확인한 예시이며, M6에서 `infra/terraform/`에 실제 파일이 생기면 이 문서를 그 파일 기준으로 고친다 |
| **[계획 이후]** | 개발 2단계 이후나 Phase 2(회원 기능을 열 때)에 만든다 |
| **[확인 필요]** | 공식 문서로 끝까지 확인하지 못해 M6에서 실제로 해 보고 정한다 |

### 1.5 용어

| 용어 | 뜻 |
| --- | --- |
| 작업 정의(task definition) / 개정(revision) | ECS에서 컨테이너 묶음(이미지, 환경 변수, 검사)을 적은 정의. 바꿀 때마다 번호가 붙은 새 개정이 생긴다. 웹과 API 컨테이너가 한 개정에 함께 들어간다 |
| 작업(task) | 작업 정의 하나를 실제로 띄운 것. 서비스는 정해진 수의 작업을 늘 띄워 둔다 |
| 사이드카 | 같은 작업 안에서 받는 컨테이너 옆에 도는 보조 컨테이너. 여기서는 Spring API |
| 블루/그린 배포 | 새 개정(그린)을 띄워 시험 경로로 먼저 확인한 뒤 운영 트래픽을 옮기고, 한동안 옛 개정(블루)을 남겨 두어 바로 되돌릴 수 있게 하는 ECS 내장 배포 방식 |
| VPC 원본(VPC origin) | CloudFront가 사설 서브넷의 내부 ALB에 직접 붙는 방식. ALB가 인터넷에 열리지 않는다 |
| 연기 시험 | 배포 직후 핵심 경로 몇 개가 동작하는지만 보는 짧은 확인(smoke test) |
| 마이그레이션 역할 / 실행 역할 | 표를 소유하고 스키마를 바꾸는 DB 역할 / API가 쓰는, 권한이 제한된 DB 역할([0008](../decisions/0008-database-roles-and-local-db.md)) |
| OIDC 페더레이션 | GitHub Actions가 키 없이 짧게 쓰는 토큰으로 AWS IAM 역할을 받는 방식 |
| PITR | 시점 복구(Point-in-time recovery). 로그로 특정 시각의 DB를 되살린다 |

## 2. 전체 구성

```
사용자 브라우저
   │ HTTPS (www.matfollow.com)
   ▼
CloudFront (전 세계 CDN, ACM 인증서, Cache-Control 기준 캐시)
   │ VPC 원본으로 내부 ALB에 넘김. 원본에는 쿠키 __session만 넘김
   ▼
내부 ALB (사설 서브넷, 서울 ap-northeast-2, 가용 영역 2개)
   ▼
ECS Fargate 서비스 matfollow (최소 1·최대 4작업, ARM64)
 ┌─────────────── 한 작업 ───────────────────┐
 │ web: Nuxt 4 (요청을 받는 컨테이너, 8080)     │
 │   │ /api 요청은 그대로 넘김, 서버 렌더링 중에는 │
 │   ▼ http://127.0.0.1:8081/api            │
 │ api: Spring Boot 4.2 (사이드카, 127.0.0.1만) │
 └──────────────────┬────────────────────────┘
                    │ 사설 서브넷, TLS, 비밀번호는 Secrets Manager
                    ▼
RDS for PostgreSQL 18 + PostGIS 3.6 (단일 AZ, 서울, 공개 접근 끔)

EventBridge Scheduler ──▶ ECS 일회성 작업 (마이그레이션, 메일 발송, pg_dump 백업, 인허가 동기화)
Secrets Manager (비밀 값) · ECR (이미지) · S3 (백업, 감사 로그, 지도 타일)
CloudWatch Logs · 지표 · 알림 · CloudTrail (관측과 감사)
Mailgun (메일 발송) · GitHub Actions (CI, 배포) · Terraform (인프라 정의)
```

관리하는 곳은 AWS, GitHub, Mailgun 세 곳이다([0025](../decisions/0025-hosting-on-aws.md)). Vercel과 Supabase는 쓰지 않는다.

| 구성 요소 | 상태 | 근거·공식 문서 |
| --- | --- | --- |
| 모노레포(`api/`, `jobs/`, `web/`, `infra/`, `docs/`) | [구축됨] | [0002](../decisions/0002-monorepo-and-stack.md) |
| CI(형식·린트·타입·시험·비밀 값 검사) | [구축됨] | [`.github/workflows/ci.yml`](../../.github/workflows/ci.yml), [0007](../decisions/0007-code-format-and-ci-gates.md) |
| 로컬 DB(PostgreSQL 18 + PostGIS 3.6) | [구축됨] | [`compose.yaml`](../../compose.yaml), [0008](../decisions/0008-database-roles-and-local-db.md) |
| Flyway 마이그레이션(Phase 1 표 35개) | [구축됨] | [0010](../decisions/0010-phase1-schema-migration.md) |
| API 운영 기본기: `preview`·`prod` 프로필, 127.0.0.1 바인딩, ECS 형식 JSON 로그, CloudFront 클라이언트 IP, W3C `traceparent` 추적, Actuator liveness·readiness | [구축됨] | [0011](../decisions/0011-api-modules-and-operations-baseline.md) |
| 컨테이너 이미지(`web`, `api`) | [구축됨] | 이 문서 6.2절, [0026](../decisions/0026-container-images.md) |
| 컨테이너 이미지(`jobs`) | [계획 M6] | 이 문서 6.2절 |
| VPC, RDS, ECS 서비스·작업, ALB, CloudFront | [계획 M6] | 이 문서 4장·7장 |
| Terraform 정의(`infra/terraform/`) | [계획 M6] | [0025](../decisions/0025-hosting-on-aws.md) |
| 배포 워크플로(`deploy.yml`) | [계획 M6] | 이 문서 7장 |
| 가짜 OIDC 공급자(로컬 로그인) | [구축됨] | `./mvnw -pl api spring-boot:test-run` |

## 3. 환경

| 환경 | 웹 | API | DB | 상태 |
| --- | --- | --- | --- | --- |
| 로컬 | 개발자 PC(`npm run dev`) | 개발자 PC(`local` 프로필, 포트 8081) | Docker `postgis/postgis:18-3.6`(`compose.yaml`). 시험은 Testcontainers로 매번 새 DB | [구축됨] |
| CI | GitHub Actions(빌드만) | GitHub Actions(`./mvnw verify`) | Testcontainers, 로컬과 같은 이미지 | [구축됨] |
| 미리보기 | ECS 서비스 `matfollow-preview`(평소 0작업, 확인할 때 1작업), `preview.matfollow.com` | 같은 작업의 Spring 사이드카 | 운영 RDS 안의 별도 DB `matfollow_preview`와 별도 DB 역할 | [계획 M6] |
| 운영 | CloudFront → 내부 ALB → ECS 서비스 `matfollow` | 같은 작업의 Spring 사이드카 | RDS 운영 인스턴스의 `matfollow` DB | [계획 M6] |

Spring 프로필은 `local`·`preview`·`prod` 셋이다(설계 "저장소·개발 규칙"). 세 프로필 모두 저장소에 있다([구축됨], [0011](../decisions/0011-api-modules-and-operations-baseline.md)). `preview`·`prod`는 `server.address: 127.0.0.1`(사이드카)과 JSON 로그를 켠다. DB 접속은 M6에서 환경 변수로 넣는다.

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

- DB를 따로 띄우지 않고 API만 확인할 때는 `./mvnw -pl api spring-boot:test-run`을 쓴다. Testcontainers가 같은 이미지로 DB를 띄우고, 시험용 가짜 OIDC 공급자도 함께 뜬다.
- 로컬 DB를 처음부터 다시 만들려면 `docker compose down -v`로 볼륨까지 지운다. initdb 스크립트는 빈 볼륨에서만 실행되므로, 역할 스크립트를 바꾼 뒤에도 이렇게 해야 한다.
- 로컬 비밀번호(`matfollow_owner`, `matfollow_app`)는 컨테이너 밖에서 쓰지 않는 값이라 저장소에 둔다([0008](../decisions/0008-database-roles-and-local-db.md)). 로컬 DB는 `127.0.0.1:5432`에만 열린다.
- 웹·API까지 운영과 같은 컨테이너 이미지로 띄우려면 `docker compose --profile app up -d --build`를 쓰고 `http://localhost:3000`을 연다. API는 `local` 프로필로 Compose의 DB에 붙는다. 이미지 확인은 `infra/docker/smoke-test.sh`(CI와 같음)로 한다([0026](../decisions/0026-container-images.md)).
- 웹이 `/api`를 Spring으로 넘기는 프록시(Nitro `routeRules`)와 가짜 OAuth2 공급자는 M4·M5에서 붙는다. 그 전에는 웹과 API를 따로 확인한다.

## 4. AWS 자원 [계획 M6]

### 4.1 계정과 이름

최소 비용안은 AWS 계정 하나에 운영과 미리보기를 함께 둔다(미리보기는 ECS 서비스, DB, DB 역할, IAM 역할로 나눈다). 모든 자원은 Terraform으로 만들고 콘솔에서 손으로 바꾸지 않는다. 아래 이름은 이 문서의 기준 이름이며, M6에서 바꾸면 이 표를 함께 고친다.

| 자원 | 이름(예시) | 설정 |
| --- | --- | --- |
| 리전 | `ap-northeast-2`(서울) | 모든 자원. CloudFront는 전 세계, CloudFront용 ACM 인증서만 `us-east-1` |
| VPC | `matfollow-vpc`, 가용 영역 2개(`a`, `c`) | 공개 서브넷 2개(Fargate 작업), 사설 서브넷 2개(내부 ALB, RDS). NAT 게이트웨이는 두지 않는다. VPC 원본을 쓰려면 VPC에 인터넷 게이트웨이가 붙어 있어야 한다 |
| ECS 클러스터 | `matfollow` | Fargate만. Container Insights는 비용을 보고 켠다 |
| ECS 서비스 | `matfollow`(운영), `matfollow-preview`(미리보기) | 작업 정의 `matfollow-web-api`(컨테이너 `web` 8080 + `api` 127.0.0.1:8081), ARM64, 운영 최소 1·최대 4작업 |
| ECS 일회성 작업 | `migrate`, `mail-dispatch`, `db-dump`, `operator-command`(이후 `license-sync`, `tiles-build`) | 4.5절 |
| RDS 인스턴스 | `matfollow-db` | PostgreSQL 18, `db.t4g.small`(필요 비용안은 `db.m7g.large` 또는 `db.t4g.medium`, [0025](../decisions/0025-hosting-on-aws.md)), 단일 AZ, 사설 서브넷, 공개 접근 끔 |
| DB | `matfollow`(운영), `matfollow_preview`(미리보기) | 앱 표는 `app` 스키마, 로그인 공식 표는 `auth` 스키마([0010](../decisions/0010-phase1-schema-migration.md)) |
| 부하 분산기 | `matfollow-alb`(내부) | 리스너 HTTP 80은 VPC 원본 전용. 호스트 규칙으로 운영(`www`)과 미리보기(`preview`)를 나눈다. 블루/그린용 시험 리스너 하나 |
| CloudFront | 배포 하나, 대체 도메인 `www.matfollow.com`, `preview.matfollow.com` | 4.7절 |
| ECR | `matfollow/web`, `matfollow/api`, `matfollow/jobs` | 올릴 때 기본 취약점 검사, 태그 변경 금지(immutable), 오래된 이미지 정리 규칙 |
| S3 | `matfollow-db-dumps`, `matfollow-audit-logs`, `matfollow-tiles`, `matfollow-tfstate` | 4.6절. 모두 공개 차단, 기본 암호화 |
| Route 53 | 호스팅 영역 `matfollow.com` | 등록처에서 네임서버를 Route 53으로 넘긴다. apex는 별칭 레코드로 CloudFront |

### 4.2 IAM 역할과 권한

사람은 루트 계정을 쓰지 않고(루트는 MFA를 켜고 잠가 둔다), IAM Identity Center 사용자로 들어온다. 사람 계정은 모두 MFA를 켠다. 앱과 배포는 아래 역할만 쓰고 장기 액세스 키를 만들지 않는다.

| 역할 | 쓰는 곳 | 주는 권한(최소) |
| --- | --- | --- |
| `matfollow-ecs-execution` | ECS 에이전트(이미지 받기, 로그 쓰기, 비밀 주입) | ECR 읽기, CloudWatch Logs 쓰기, 그 작업이 쓰는 비밀만 `secretsmanager:GetSecretValue` |
| `matfollow-api-task` | 운영 서비스의 컨테이너 | 지금은 없음(DB는 비밀번호, 메일은 Job이 보냄). 필요할 때 더한다 |
| `matfollow-preview-task` | 미리보기 서비스의 컨테이너 | 없음. 실행 역할도 미리보기 비밀만 읽는 별도 역할을 쓴다 |
| `matfollow-jobs-task` | 정기 작업 | 덤프·타일 버킷 쓰기만 |
| `matfollow-deployer` | GitHub Actions(OIDC) | ECR 올리기, 작업 정의 등록, 서비스 갱신, 일회성 작업 실행, 위 역할에 대한 `iam:PassRole`(이 역할들로만 제한) |
| `matfollow-scheduler` | EventBridge Scheduler | `ecs:RunTask`(정해진 작업 정의만), 실행·작업 역할 `iam:PassRole` |
| `matfollow-terraform` | 인프라 PR을 합칠 때 Terraform 실행(OIDC) | 이 계정의 matfollow 자원 관리. 운영 배포 역할과 나눈다 |

DB 마이그레이션은 별도 DB 역할(`matfollow_owner`)의 비밀번호로 하므로, 0008의 "배포 서비스 계정이 DB 소유 권한까지 갖는다"는 문제(옛 부록 B2)가 생기지 않는다.

### 4.3 RDS for PostgreSQL

| 설정 | 값 | 비고 |
| --- | --- | --- |
| 버전 | PostgreSQL 18 최신 마이너, 자동 마이너 업그레이드 켬 | [0003](../decisions/0003-database-and-data-access.md), [0025](../decisions/0025-hosting-on-aws.md) |
| 연결 | 공개 접근 끔, 사설 서브넷의 DB 서브넷 그룹. 보안 그룹은 ECS 작업 보안 그룹에서 오는 5432만 받는다 | 설계 "인증과 보안" |
| 인증 | 역할마다 비밀번호. 마스터 비밀번호는 RDS가 Secrets Manager에서 관리하고(manage master user password), 앱 역할 비밀번호도 Secrets Manager에 둔다 | IAM DB 인증은 JDBC 래퍼 의존성이 늘어 쓰지 않는다([0025](../decisions/0025-hosting-on-aws.md)) |
| 전송 암호화 | 파라미터 `rds.force_ssl=1`. JDBC는 `sslmode=verify-full`과 RDS 인증서 묶음 | [확인 필요] 인증서 묶음을 이미지에 넣는 방법은 M6 |
| 저장 암호화 | 켬(AWS 관리 키) | |
| 감사 | 파라미터 그룹 `shared_preload_libraries`에 `pgaudit`, 로그를 CloudWatch Logs로 내보냄 | 운영 매뉴얼 9장 |
| 자동 백업 | 보관 7일(최대 35일), 백업 창 서울 새벽(예: 03:00 KST) | [자동 백업](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/USER_WorkingWithAutomatedBackups.html) |
| 시점 복구(PITR) | 자동 백업을 켜면 보관 기간 안의 시각으로 새 인스턴스를 만든다 | [시점 복구](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/USER_PIT.html) |
| 유지보수 창 | 일요일 새벽(예: 04:00 KST) | 오픈 직후 등 중요한 기간은 자동 마이너 업그레이드를 잠시 끈다 |
| 삭제 방지 | 켬, 지울 때 마지막 스냅숏 남김 | 실수로 인스턴스를 지우는 것을 막는다 |
| 확장 | `postgis`, `pg_trgm`(`app` 스키마, [0018](../decisions/0018-backup-scope-includes-passkeys.md)), `pg_cron`(만료 세션 정리: `delete from auth.spring_session where expiry_time < 지금 밀리초`) | `pg_cron`은 `shared_preload_libraries`에 넣고 `cron.database_name=matfollow`로 둔다([pg_cron](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/PostgreSQL_pg_cron.html)). 작업 등록은 Flyway가 아니라 `infra/` 스크립트로 한다(1단계 계획) |
| 최대 연결 | 인스턴스 메모리로 정해지는 기본값. `db.t4g.small`은 약 200 | 연결 예산은 운영 매뉴얼 4.4절. [확인 필요] 실제 값은 `show max_connections`로 확인 |

DB 안의 역할([0008](../decisions/0008-database-roles-and-local-db.md)). 운영도 로컬과 같은 이름을 쓴다.

| 역할 | 로컬·시험 | 운영 |
| --- | --- | --- |
| 마이그레이션 역할(표 소유) | `matfollow_owner` | `matfollow_owner`(비밀번호는 Secrets Manager, `migrate` 작업만 읽음) |
| 실행 역할(API) | `matfollow_app` | `matfollow_app` |
| 정기 작업 역할 | (없음) | `matfollow_jobs`. 필요한 표 권한은 2단계에서 마이그레이션으로 준다 |
| 미리보기 역할 | (없음) | `matfollow_preview_owner`, `matfollow_preview_app`. `matfollow_preview` DB에만 `CONNECT` |

Flyway 자리표시자 `app_role`은 운영에서도 `matfollow_app`이다(따옴표 문제 없음). PostgreSQL은 DB의 `CONNECT` 권한을 기본으로 `PUBLIC`에 주므로, 미리보기 역할이 운영 DB에 붙지 못하게 `revoke connect on database matfollow from public`을 DB 설정 스크립트에 넣는다.

### 4.4 ECS 서비스와 작업 정의

한 작업 정의에 두 컨테이너를 넣는다. Fargate 작업은 `awsvpc` 네트워크라 같은 작업의 컨테이너끼리 `localhost`로 통신한다([작업 네트워크](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/task-networking-awsvpc.html)).

| 항목 | 값 | 이유 |
| --- | --- | --- |
| 받는 컨테이너 | `web`(Nuxt, 포트 8080, ALB 대상) | 사용자 요청은 모두 Nuxt가 받고 `/api`는 Spring으로 넘긴다 |
| 사이드카 | `api`(Spring, `127.0.0.1:8081`, 포트 매핑 없음) | 밖에서 Spring에 바로 닿지 않는다 |
| 시작 순서 | `web`의 `dependsOn`: `api`가 `HEALTHY` | [컨테이너 의존](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/task_definition_parameters.html) |
| 상태 검사 | `api`: 컨테이너 안에서 `http://127.0.0.1:8081/actuator/health/readiness`를 부르는 명령. `web`: ALB 대상 그룹 검사 | 컨테이너 검사는 컨테이너 안에서 돌아 127.0.0.1 바인딩과 맞는다. [확인 필요] 검사 명령에 쓸 도구(`curl` 등)가 JRE 이미지에 있는지 |
| 크기 | 최소 비용안 0.5 vCPU·2GB, 필요 비용안 1 vCPU·2GB. ARM64 | [0025](../decisions/0025-hosting-on-aws.md) 비용표. Spring Boot AOT 캐시로 시작 시간을 줄인다 |
| 작업 수 | 최소 1, 최대 4(대상 추적 자동 확장, CPU 60%) | 최대 4 × Hikari 5 = DB 연결 20 |
| 네트워크 | 공개 서브넷, 공인 IP 켬(밖으로 나가는 호출용: Mailgun, 카카오·Google). 보안 그룹은 ALB 보안 그룹에서 오는 8080만 받는다 | NAT 게이트웨이(월 수십 달러)를 두지 않기 위해서다 |
| 로그 | `awslogs` 드라이버, 로그 그룹 `/matfollow/web`, `/matfollow/api`, 보관 30일 | 운영 매뉴얼 5장 |
| 배포 방식 | ECS 내장 블루/그린(시험 리스너, 일시 정지 훅으로 연기 시험, 굽는 시간 10분) | 7.1절 |
| 비밀 | 작업 정의의 `secrets`로 Secrets Manager 값을 환경 변수에 넣는다 | 5장 |

작업 정의는 M6에서 Terraform(`infra/terraform/`)에 둔다. 핵심 부분의 예시:

```json
{
  "family": "matfollow-web-api",
  "requiresCompatibilities": ["FARGATE"],
  "runtimePlatform": { "cpuArchitecture": "ARM64", "operatingSystemFamily": "LINUX" },
  "networkMode": "awsvpc",
  "cpu": "512",
  "memory": "2048",
  "containerDefinitions": [
    {
      "name": "web",
      "image": "<계정>.dkr.ecr.ap-northeast-2.amazonaws.com/matfollow/web:<SHA>",
      "portMappings": [{ "containerPort": 8080 }],
      "environment": [{ "name": "PORT", "value": "8080" }, { "name": "HOST", "value": "0.0.0.0" }],
      "dependsOn": [{ "containerName": "api", "condition": "HEALTHY" }]
    },
    {
      "name": "api",
      "image": "<계정>.dkr.ecr.ap-northeast-2.amazonaws.com/matfollow/api:<SHA>",
      "environment": [{ "name": "SPRING_PROFILES_ACTIVE", "value": "prod" }],
      "secrets": [{ "name": "SPRING_DATASOURCE_PASSWORD", "valueFrom": "<비밀 ARN>" }],
      "healthCheck": {
        "command": ["CMD-SHELL", "curl -fsS http://127.0.0.1:8081/actuator/health/readiness || exit 1"],
        "startPeriod": 60
      }
    }
  ]
}
```

### 4.5 ECS 일회성 작업과 EventBridge Scheduler

| 작업 | 하는 일 | 실행 | 상태 |
| --- | --- | --- | --- |
| `migrate` | Flyway 마이그레이션(`api` 이미지를 마이그레이션 모드로 실행하거나 Flyway 전용 실행). `matfollow_owner`로 붙는다 | 배포 워크플로가 실행하고 끝날 때까지 기다려 종료 코드를 확인 | [계획 M6] |
| `mail-dispatch` | `mail_outbox`의 대기 행을 Mailgun으로 보내고, 받는 주소를 보낸 뒤 5일 안에 지움(POL-PRIV-04) | EventBridge Scheduler, 5분 간격(시작값, 부록 B10) | [계획 M6] |
| `db-dump` | `pg_dump --format=custom --filter=infra/backup/pg-dump-filter.txt`로 `app`·`auth` 스키마와 확장을 덤프해 `matfollow-db-dumps` 버킷에 올림. 운영자 패스키는 담고, 로그인 세션 표는 구조만 담고 데이터는 뺀다([0018](../decisions/0018-backup-scope-includes-passkeys.md)) | EventBridge Scheduler, 매일 04:30 KST | [계획 M6] |
| `operator-command` | 일회용 관리 명령. `api` 이미지를 `SPRING_MAIN_WEBAPPLICATIONTYPE=none`과 `MATFOLLOW_COMMAND_*`로 실행한다: 첫 소유자 만들기(`bootstrap-owner`), 패스키 초기화(`reset-passkeys`). 운영 매뉴얼 10.4절 절차대로 소유자가 손으로 실행한다. 개인 식별 값은 실행할 때의 재정의(`--overrides`)로만 넣어 작업 정의에 남지 않는다([0023](../decisions/0023-operator-admin-commands-and-passkey-reset.md)) | 손으로(`aws ecs run-task --overrides`) | 코드 [구축됨], 작업 [계획 M6] |
| `license-sync` | 인허가 자료 적재·동기화, `sync_runs`에 결과 기록 | EventBridge Scheduler, 매일 | [계획 이후] 2단계 |
| `tiles-build` | 영업 중인 전국 식당 PMTiles 생성 | EventBridge Scheduler, 매일 | [계획 이후] Phase 2 |

- EventBridge Scheduler의 시간대는 `Asia/Seoul`로 둔다([ECS 작업 예약](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/tasks-scheduled-eventbridge-scheduler.html)). DB에는 모두 UTC(`timestamptz`)로 저장한다.
- 작업은 서비스와 같은 공개 서브넷·보안 그룹 규칙으로 돈다(밖으로만 나가고 들어오는 연결은 받지 않음).
- 재시도는 간격을 늘려 가며 3번까지다(설계 "용량과 복원력 기준"). 스케줄러 재시도는 작업 시작 실패만 다시 하므로, 작업 안의 실패는 작업이 스스로 다시 하거나 다음 실행이 이어받게 만든다.

### 4.6 S3

| 버킷 | 담는 것 | 보관 |
| --- | --- | --- |
| `matfollow-db-dumps` | 매일 `pg_dump` 결과 | 일별 30일, 월별 12개월(수명 주기 규칙). 3-2-1 백업 원칙의 "다른 한 벌". 버전 관리 켬 |
| `matfollow-audit-logs` | CloudTrail 기록, CloudWatch Logs에서 내보낸 감사 로그(pgAudit), `admin_audit_logs` 매일 백업 | Object Lock(규정 준수 모드). 접속기록 2년 이상, 권한 기록 3년 |
| `matfollow-tiles` | PMTiles 지도 파일 | Phase 2. CloudFront 원본(원본 접근 제어), 부분 요청 지원 |
| `matfollow-tfstate` | Terraform 상태 | 버전 관리 켬, 공개 차단. 상태 잠금도 이 버킷으로 한다 |

### 4.7 CloudFront와 도메인

- 원본: 내부 ALB를 VPC 원본으로 붙인다([VPC 원본](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/private-content-vpc-origins.html)). ALB 보안 그룹은 CloudFront가 만드는 `CloudFront-VPCOrigins-Service-SG`에서 오는 요청만 받는다.
- 캐시 정책: 원본의 `Cache-Control`을 따른다(최소 TTL 0). 캐시 키에 `__session` 쿠키를 넣어 로그인한 응답이 남에게 가지 않게 한다. 공개 페이지는 쿠키를 만들지 않으므로 대부분 같은 키로 캐시된다([0013](../decisions/0013-api-conventions-and-errors.md)의 공개 캐시 규칙 그대로).
- 원본 요청 정책: 쿠키는 `__session`만, 헤더는 `Host`, `Origin`, `Accept-Language`와 `CloudFront-Viewer-Address`(클라이언트 IP, [CloudFront 헤더](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/adding-cloudfront-headers.html))를 넘긴다. 쿠키를 하나만 넘기는 것은 Firebase Hosting 때와 같은 성질이라 세션 쿠키 이름 `__session`은 그대로 둔다([0004](../decisions/0004-authentication.md)).
- 원본 응답 시간 제한은 60초로 둔다(기본 30초). 오래 걸리는 일은 일회성 작업으로 돌린다.
- 인증서: CloudFront용 ACM 인증서는 `us-east-1`에서 DNS 검증으로 받는다. 자동 갱신된다.
- `matfollow.com`(apex)은 Route 53 별칭 레코드로 CloudFront에 보내고, CloudFront Functions로 `https://www.matfollow.com`에 301로 넘긴다.
- 도메인은 국내 등록처에서 관리하고(세금계산서), 네임서버만 Route 53으로 넘긴다. 자동 갱신과 이전 잠금을 켠다.
- [확인 필요] `CloudFront-Viewer-Address`가 ALB를 거쳐 Nuxt와 Spring까지 그대로 오는지는 M6에서 실제 요청으로 확인한다(1단계 계획 M6-6).

### 4.8 메일(Mailgun) [계획 M6]

- 발신 도메인은 하나(무료 요금제 한도)다. 본 도메인의 평판과 나누기 위해 하위 도메인(예: `mg.matfollow.com`)을 발신 도메인으로 쓰기를 권한다.
- Mailgun 화면이 알려 주는 SPF(`v=spf1 include:mailgun.org ~all`), DKIM(TXT) 레코드를 Route 53에 넣는다. 받는 메일이 필요 없으면 MX는 넣지 않아도 되고, 열람·클릭 추적을 쓰지 않으면 추적용 CNAME도 필요 없다([Mailgun 도메인 문서](https://documentation.mailgun.com/docs/mailgun/user-manual/domains/)).
- DMARC는 `_dmarc.matfollow.com`에 `v=DMARC1; p=none; rua=mailto:<보고 받을 주소>`로 시작해 보고서를 본 뒤 `quarantine`으로 올린다. Gmail은 모든 발신자에게 SPF 또는 DKIM과 TLS를 요구하고, 하루 5천 통 이상이면 SPF·DKIM·DMARC를 모두 요구한다([Gmail 발신자 가이드라인](https://support.google.com/mail/answer/81126)).
- API 키는 Secrets Manager에 두고 `mail-dispatch` 작업만 읽는다.

## 5. 환경 변수와 비밀 값

원칙(설계 "비밀 값", [CLAUDE.md](../../CLAUDE.md)):

- 비밀 값은 저장소에 두지 않는다. 운영 비밀은 Secrets Manager에만 두고 ECS가 작업 정의의 `secrets`로 환경 변수에 넣는다. Terraform 코드와 상태에 비밀 값을 적지 않는다(비밀은 Terraform이 이름만 만들고 값은 콘솔이나 CLI로 넣는다).
- 화면에 필요한 공개 값과 비밀이 아닌 설정은 작업 정의의 `environment`로 둔다.
- 로컬은 `.env`(커밋하지 않음)를 쓰고, [`.env.example`](../../.env.example)에 이름과 설명만 적는다.
- 앱 설정은 `matfollow.*` 하나의 `MatfollowProperties`로 묶어 시작할 때 검증한다. 값이 규칙에 맞지 않으면 앱이 뜨지 않는다([구축됨], [0011](../decisions/0011-api-modules-and-operations-baseline.md)).

아래 표는 지금까지의 설계로 정해진 값이다. 이름은 Spring Boot 환경 변수 바인딩 규칙(점은 `_`, 대시는 빼고 대문자)과 Nuxt `runtimeConfig` 규칙(`NUXT_`, 공개 값은 `NUXT_PUBLIC_`)을 따른다. 정확한 이름은 해당 마일스톤에서 코드와 함께 확정하고, 확정되면 이 표를 고친다.

### 5.1 API(`api` 컨테이너)

| 이름 | 예시·설명 | 비밀 | 환경 | 상태 |
| --- | --- | --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | `local` / `preview` / `prod` | 아니요 | 전체 | [구축됨] |
| `SPRING_HTTP_CLIENTS_CONNECTTIMEOUT` / `SPRING_HTTP_CLIENTS_READTIMEOUT` | 외부 HTTP 시간 제한(Spring Boot 표준 `spring.http.clients.*`). 기본 2초 / 5초(`application.yml`). 바꿀 때만 넣는다([0013](../decisions/0013-api-conventions-and-errors.md)) | 아니요 | 전체 | [구축됨] |
| `SPRING_DATASOURCE_URL` | 로컬: `jdbc:postgresql://localhost:5432/matfollow`(`application-local.yml`에 있음). 운영: `jdbc:postgresql://<RDS 엔드포인트>:5432/matfollow?sslmode=verify-full` | 아니요 | 전체 | 로컬 [구축됨], 운영 [계획 M6] |
| `SPRING_DATASOURCE_USERNAME` | 로컬·운영 `matfollow_app`, 미리보기 `matfollow_preview_app` | 아니요 | 전체 | 로컬 [구축됨], 운영 [계획 M6] |
| `SPRING_DATASOURCE_PASSWORD` | 실행 역할 비밀번호. 로컬은 `application-local.yml`의 로컬 전용 값 | **예** | 운영·미리보기 | [계획 M6] |
| `SPRING_DATASOURCE_HIKARI_MAXIMUMPOOLSIZE` | `5`(최대 작업 4 × 5 = 20) | 아니요 | 운영·미리보기 | [계획 M6] |
| `SPRING_FLYWAY_ENABLED` | 운영·미리보기 API는 `false`가 `application-prod.yml`·`application-preview.yml`에 이미 있어 넣지 않는다. `migrate` 작업이 `api` 이미지로 돌면 이 작업에만 `true`를 넣는다 | 아니요 | `migrate` 작업 | 프로필 값 [구축됨], 작업 [계획 M6] |
| `SPRING_FLYWAY_USER` / `SPRING_FLYWAY_PASSWORD` | 마이그레이션 역할 `matfollow_owner`와 그 비밀번호 | 비밀번호 **예** | `migrate` 작업 | [계획 M6] |
| `SPRING_FLYWAY_PLACEHOLDERS_APP_ROLE` | 실행 역할 이름. 운영 `matfollow_app`, 미리보기 `matfollow_preview_app` | 아니요 | `migrate` 작업 | 로컬 [구축됨], 운영 [계획 M6] |
| `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_KAKAO_CLIENTID` | 카카오 앱 REST API 키. 없으면 API가 시작하지 않는다 | 아니요 | 운영·미리보기 | 설정 [구축됨], 값 [계획 M6] |
| `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_KAKAO_CLIENTSECRET` | 카카오 클라이언트 시크릿(토큰 요청 본문으로 보냄, `client_secret_post`) | **예** | 운영·미리보기 | 설정 [구축됨], 값 [계획 M6] |
| `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_GOOGLE_CLIENTID` | Google OAuth 클라이언트 ID. 없으면 API가 시작하지 않는다 | 아니요 | 운영·미리보기 | 설정 [구축됨], 값 [계획 M6] |
| `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_GOOGLE_CLIENTSECRET` | Google OAuth 클라이언트 시크릿 | **예** | 운영·미리보기 | 설정 [구축됨], 값 [계획 M6] |
| `MATFOLLOW_LOGIN_BASEURL` | 로그인 콜백 주소의 앞부분. 운영은 `https://www.matfollow.com`이 `application-prod.yml`에 있어 넣지 않는다. 미리보기는 `https://preview.matfollow.com` | 아니요 | 미리보기 | 설정 [구축됨], 미리보기 [계획 M6] |
| `MATFOLLOW_LOGIN_PASSKEY_RPID` | 패스키 신뢰 당사자 ID(RP ID). 운영 `matfollow.com`은 `application-prod.yml`에 있어 넣지 않는다. 미리보기는 `preview.matfollow.com`(넣지 않으면 로컬 기본값 `localhost`라 패스키가 동작하지 않음). 바꾸면 이미 등록한 패스키를 쓸 수 없다([0020](../decisions/0020-passkey-second-factor.md)) | 아니요 | 미리보기 | 설정 [구축됨], 미리보기 [계획 M6] |
| `MATFOLLOW_WEB_ORIGINS` | 화면 출처(쉼표로 여럿). 로그인 없는 쓰기(운영자 초대 확인 등)는 이 출처에서 온 요청만 받고, 패스키 허용 출처의 기본값이다([0022](../decisions/0022-operator-invitation-links.md)). 운영 `https://www.matfollow.com`은 `application-prod.yml`에 있다. 미리보기는 `https://preview.matfollow.com`. 로컬 기본값은 `http://localhost:3000` | 아니요 | 미리보기 | 설정 [구축됨], 미리보기 [계획 M6] |
| `MATFOLLOW_COMMAND_NAME` | 일회용 관리 명령 이름(`bootstrap-owner`, `reset-passkeys`). 있으면 명령을 한 번 실행하고 끝난다. API 서비스에는 넣지 않는다 | 아니요 | `operator-command` 작업 | 코드 [구축됨], 작업 [계획 M6] |
| `MATFOLLOW_COMMAND_PROVIDER`, `MATFOLLOW_COMMAND_SUBJECT`, `MATFOLLOW_COMMAND_NICKNAME` | 첫 소유자의 공급자(`kakao`·`google`), 그 공급자의 사용자 번호(`sub`, 개인 식별 값), 화면 이름. 실행할 때의 재정의로만 넣는다 | 아니요(개인 식별 값이라 저장소·작업 정의에 두지 않음) | `operator-command` 작업 | 코드 [구축됨], 작업 [계획 M6] |
| `MATFOLLOW_COMMAND_PUBLICID`, `MATFOLLOW_COMMAND_REASON` | 패스키를 초기화할 운영자의 공개 회원 번호와 사유(활동 기록) | 아니요 | `operator-command` 작업 | 코드 [구축됨], 작업 [계획 M6] |
| `MATFOLLOW_LOGIN_PASSKEY_ALLOWEDORIGINS` | 패스키를 받을 화면 주소(쉼표로 여럿). 넣지 않으면 `MATFOLLOW_WEB_ORIGINS`와 같다. 화면 출처와 다를 때만 넣는다 | 아니요 | (필요할 때) | 설정 [구축됨] |

운영자 로그인 설정([0019](../decisions/0019-operator-login-and-session.md)) [구축됨: 코드 / 계획 M6: 콘솔 등록]:

- 로그인 콜백 주소(카카오·Google 개발자 콘솔에 등록): 운영 `https://www.matfollow.com/api/login/oauth2/code/kakao`, `https://www.matfollow.com/api/login/oauth2/code/google`. Spring Security 기본 경로 앞에 `/api`를 붙여 Nuxt 프록시를 거친다(API 명세서 9.1).
- 요청하는 범위는 `openid`뿐이다. 카카오는 [내 애플리케이션] > [카카오 로그인]에서 OpenID Connect를 켜고, 동의 항목은 고르지 않는다. 클라이언트 시크릿은 켠다. Google은 OAuth 동의 화면에 추가 범위를 넣지 않는다.
- 발급자(`iss`)는 시작할 때 공급자에 묻지 않고 설정으로 확인한다: 카카오 `https://kauth.kakao.com`(`matfollow.login.issuer-uris.kakao`), Google은 Spring Security 기본값 `https://accounts.google.com`.
- 미리보기는 주소가 `https://preview.matfollow.com` 하나로 고정이라 콘솔에 콜백 주소를 등록할 수 있다. 운영과 섞이지 않게 미리보기용 OAuth 앱을 따로 만든다. 로컬은 `./mvnw -pl api spring-boot:test-run`이 시험용 가짜 OIDC 공급자와 함께 뜬다.
- 세션: `auth.spring_session`(Spring Session JDBC), 쿠키 `__session`(HttpOnly·Secure·SameSite=Lax), 30분 유휴(`spring.session.timeout`)·12시간 절대(`matfollow.login.absolute-timeout`). 만료 세션 행은 `pg_cron` 작업이 지우고(4.3절), API 안의 Spring Session 정리 작업은 끈다(`spring.session.jdbc.cleanup-cron: "-"`). 정리 작업이 아직 없어도 만료된 세션은 읽을 때 걸러진다.
- 패스키(2단계, [0020](../decisions/0020-passkey-second-factor.md)): 신뢰 당사자 ID는 운영 `matfollow.com`, 허용 출처는 `https://www.matfollow.com`이다. 패스키는 RP ID에 묶이므로 도메인을 바꾸면 운영자가 패스키를 다시 등록해야 한다. 저장은 `auth.user_entities`·`auth.user_credentials`(Spring Security 공식 표)이고, API 연결의 검색 경로에 `auth`를 더한다(`spring.datasource.hikari.data-source-properties.currentSchema: public,auth`, `application.yml`에 있어 넣지 않는다). 로컬은 `localhost`·`http://localhost:3000`.

### 5.2 웹(`web` 컨테이너)

| 이름 | 예시·설명 | 비밀 | 상태 |
| --- | --- | --- | --- |
| `PORT` / `HOST` | `8080` / `0.0.0.0`. ECS는 `PORT`를 넣어 주지 않으므로 작업 정의에 적는다 | 아니요 | [계획 M6] |
| `NUXT_API_BASE` | 브라우저의 `/api/**` 요청을 넘길 Spring 주소. 기본 `http://127.0.0.1:8081/api`(같은 작업의 API). 리다이렉트는 따라가지 않고 브라우저에 돌려준다([0024](../decisions/0024-admin-login-screens.md)) | 아니요 | 설정 [구축됨], 배포 [계획 M6] |
| `NUXT_PUBLIC_SITE_URL` | `https://www.matfollow.com`(canonical, JSON-LD) | 아니요 | [계획 M5] |

### 5.3 정기 작업(`jobs`)

| 이름 | 설명 | 비밀 | 상태 |
| --- | --- | --- | --- |
| `SPRING_DATASOURCE_URL` / `_USERNAME` / `_PASSWORD` | API와 같은 형식, 사용자는 `matfollow_jobs` | 비밀번호 **예** | [계획 M6] |
| `MAILGUN_API_KEY` | Mailgun 발송 키(`mail-dispatch`만) | **예** | [계획 M6] |
| `MAILGUN_DOMAIN` | 발신 도메인(예: `mg.matfollow.com`) | 아니요 | [계획 M6] |
| `DB_DUMP_BUCKET` | `matfollow-db-dumps` | 아니요 | [계획 M6] |
| (공공데이터포털 인증키) | 인허가 API 키. 이름은 2단계에서 정함 | **예** | [계획 이후] |

### 5.4 GitHub Actions

| 이름 | 종류 | 설명 | 상태 |
| --- | --- | --- | --- |
| `AWS_REGION` | 저장소 변수(Variables) | `ap-northeast-2` | [계획 M6] |
| `AWS_DEPLOY_ROLE_ARN` | 저장소 변수 | `arn:aws:iam::<계정>:role/matfollow-deployer`. 비밀이 아니다 | [계획 M6] |
| `AWS_TERRAFORM_ROLE_ARN` | 저장소 변수 | `arn:aws:iam::<계정>:role/matfollow-terraform` | [계획 M6] |

액세스 키를 만들지 않는다. GitHub 저장소 비밀(Secrets)에 AWS 자격을 넣지 않는다.

## 6. 빌드

### 6.1 지금 있는 빌드 [구축됨]

| 대상 | 명령 | 결과 |
| --- | --- | --- |
| API(+ jobs) | `./mvnw verify` | Spotless 형식 검사 → 컴파일 → Testcontainers 시험 → `api/target/*.jar` |
| 웹 | `cd web && npm ci && npm run build` | `web/.output/`(Nitro 서버, `node .output/server/index.mjs`로 실행) |

### 6.2 컨테이너 이미지 [구축됨: `web`·`api` / 계획 M6: `jobs`, 레지스트리]

운영 이미지는 ARM64(Graviton)로 빌드한다.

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
- 태그는 Git 커밋 SHA. `latest`는 쓰지 않는다. ECR 저장소는 태그 변경 금지로 둔다. [계획 M6]
- 바뀌지 않은 쪽은 직전 이미지를 그대로 쓴다(웹만 바뀐 PR도 API는 직전 이미지). [계획 M6]
- 빌드마다 SBOM을 만든다: API·jobs는 CycloneDX Maven 플러그인, 웹은 `npm sbom`. 이미지와 함께 보관한다(설계 "취약점 관리"). [계획 M6]
- ECR 기본 검사(올릴 때)를 켠다. [계획 M6]

## 7. 배포

### 7.1 배포 흐름 [계획 M6]

`main`에 PR을 합치면 GitHub Actions의 `deploy.yml`이 아래를 순서대로 한다. 어느 단계든 실패하면 거기서 멈추고, 운영 트래픽은 직전 개정(블루)에 그대로 남는다.

```
1. CI 통과 확인(ci.yml의 "CI 통과")
2. OIDC로 matfollow-deployer 역할을 받음(액세스 키 없음)
3. 바뀐 이미지 빌드 → ECR에 커밋 SHA 태그로 올림
4. migrate 작업 실행, 끝날 때까지 기다려 종료 코드 0 확인. 앞으로 호환되는 추가형 마이그레이션만
5. 새 작업 정의 개정 등록 → 서비스 갱신(블루/그린)
6. 그린이 시험 리스너에 붙으면 일시 정지 훅에서 연기 시험 → 통과하면 계속
7. 운영 트래픽을 그린으로 옮기고, 굽는 시간(10분) 동안 블루를 남김
8. 배포 기록(작업 정의 개정, 커밋 SHA)을 작업 요약에 남김
```

명령 예시(공식 문서 기준, M6에서 `deploy.yml`에 맞춰 고친다):

```bash
# 4) 마이그레이션
TASK=$(aws ecs run-task --cluster matfollow --task-definition migrate --launch-type FARGATE \
  --network-configuration "awsvpcConfiguration={subnets=[<공개 서브넷>],securityGroups=[<작업 SG>],assignPublicIp=ENABLED}" \
  --query 'tasks[0].taskArn' --output text)
aws ecs wait tasks-stopped --cluster matfollow --tasks "$TASK"
aws ecs describe-tasks --cluster matfollow --tasks "$TASK" --query 'tasks[0].containers[0].exitCode'   # 0이어야 함

# 5) 새 개정 등록과 서비스 갱신(나머지 설정은 Terraform이 정한 그대로)
aws ecs register-task-definition --cli-input-json file://task-definition.json
aws ecs update-service --cluster matfollow --service matfollow --task-definition matfollow-web-api:<새 개정>
```

- 서비스 설정(검사, 배포 방식, 네트워크, 작업 수)의 원본은 Terraform이다. 설정을 바꿀 때는 `infra/terraform/`을 고치는 PR을 올리고, 평소 배포는 위처럼 이미지만 바꾼다. Terraform은 작업 정의의 이미지 변경을 무시하게 둔다(`lifecycle.ignore_changes`).
- 연기 시험은 시험 리스너로 화면 첫 페이지와 공개 API `GET /api/v1/site-settings`가 200을 돌려주는지 본다. 이 API는 DB를 읽으므로 API와 DB 연결을 함께 확인한다. Actuator는 밖에 열지 않는다.
- [확인 필요] 일시 정지 훅을 GitHub Actions에서 기다렸다가 `ContinueServiceDeployment`로 넘기는 방식과 Lambda 훅 중 무엇이 단순한지는 M6에서 정한다([블루/그린 배포](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/deployment-type-blue-green.html)).
- 워크플로 권한: 배포 작업에만 `id-token: write`를 주고 나머지는 `contents: read`다. 외부 액션은 커밋 SHA로 고정한다([0007](../decisions/0007-code-format-and-ci-gates.md)).
- `matfollow-deployer` 역할의 신뢰 정책은 GitHub 발급자(`token.actions.githubusercontent.com`)를 믿되, `aud`는 `sts.amazonaws.com`, `sub`는 `repo:jshin1308/matfollow:ref:refs/heads/main`으로 건다. 운영 배포는 `main`에서만 허용한다([GitHub OIDC와 AWS](https://docs.github.com/actions/deployment/security-hardening-your-deployments/configuring-openid-connect-in-amazon-web-services)).

### 7.2 DB 마이그레이션 규칙 [구축됨: 규칙 / 계획 M6: 작업]

- 앞으로만 간다. 적용한 파일은 고치지 않는다([0003](../decisions/0003-database-and-data-access.md)).
- 블루/그린 배포 중에는 옛 개정과 새 개정이 함께 돈다(굽는 시간 포함). 그래서 마이그레이션은 옛 코드가 계속 돌 수 있는 추가형만 한다.
- 열·표를 지우거나 이름을 바꿀 때는 두 번의 배포로 나눈다: ① 새 열 추가 + 코드가 둘 다 읽음 → ② 옛 열 삭제.
- 새 표에는 실행 역할 권한을 같은 마이그레이션에서 준다([0008](../decisions/0008-database-roles-and-local-db.md)). 빠뜨리면 `AppRolePrivilegeTests`가 실패한다.
- 되돌리기는 새 마이그레이션으로만 한다. Flyway `undo`는 쓰지 않는다.
- 운영·미리보기 API는 시작할 때 Flyway를 돌리지 않는다(`prod`·`preview` 프로필의 `spring.flyway.enabled: false` [구축됨], `ProfileConfigTests`가 확인). 마이그레이션은 `migrate` 작업만 한다. 실행 역할은 표를 만들 권한이 없어 어차피 실패한다([0017](../decisions/0017-admin-ids-uptime-target-and-deploy-migrations.md)).

### 7.3 미리보기 [계획 M6]

Cloud Run처럼 PR마다 거의 공짜로 리비전을 띄울 수 없어, 미리보기 환경을 하나 두고 필요할 때만 켠다([0025](../decisions/0025-hosting-on-aws.md)).

- ECS 서비스 `matfollow-preview`는 평소 0작업이다. PR에 `preview` 라벨을 붙이면 워크플로가 그 PR의 이미지로 서비스를 갱신하고 1작업으로 올린다. 라벨을 떼거나 PR이 닫히면 0으로 내린다.
- 한 번에 PR 하나만 미리보기에 올라간다. 겹치면 나중 것이 이전 것을 덮는다(작업 요약에 어느 PR이 올라갔는지 남김).
- 미리보기는 운영과 다른 실행 역할·비밀·DB 역할을 쓴다. PR 코드는 운영 DB에 붙을 비밀번호를 받지 못한다(옛 부록 B5의 문제가 없어진다).
- 같은 저장소의 PR만 미리보기를 만든다(포크 PR에는 AWS 자격이 가지 않는다).
- 주소는 `https://preview.matfollow.com`이다. CloudFront와 ALB의 호스트 규칙으로 나눈다. 검색 엔진에 노출되지 않게 웹이 미리보기에서 `noindex`를 붙인다.

## 8. 되돌리기 [계획 M6]

### 8.1 앱 되돌리기

웹과 API는 한 작업 정의 개정이라 함께 되돌아간다.

- **굽는 시간(배포 뒤 10분) 안**: 블루가 아직 떠 있으므로 배포를 멈추고 블루로 되돌린다. 새로 작업을 띄우지 않아 바로 끝난다. CloudWatch 알림을 배포에 걸어 두면 ECS가 자동으로 되돌린다([확인 필요] 알림 연결 방식은 M6).
- **그 뒤**: 이전 개정으로 서비스를 다시 갱신한다. 새 작업을 띄우므로 몇 분 걸린다.

```bash
aws ecs list-task-definitions --family-prefix matfollow-web-api --sort DESC --max-items 5
aws ecs update-service --cluster matfollow --service matfollow --task-definition matfollow-web-api:<이전 개정>
```

판단 기준과 확인 절차는 [되돌리기 안내서](../runbooks/rollback.md)에 있다.

### 8.2 DB 되돌리기

- 마이그레이션은 추가형만 하므로 앱을 되돌려도 DB는 그대로 둔다(7.2절).
- 스키마를 되돌려야 하면 새 마이그레이션으로 한다. 데이터를 되살려야 하면 [DB 복구 안내서](../runbooks/restore-database.md)를 쓴다.

### 8.3 인프라 되돌리기

Terraform으로 바꾼 설정(CloudFront, ALB, 서비스 설정 등)은 그 PR을 되돌리는 PR을 합쳐 되돌린다. 콘솔에서 손으로 고치지 않는다.

## 9. 처음 한 번 하는 일(구축 순서) [계획 M6]

사용자 작업(계정·결제·도메인)과 개발자 작업을 나눈다. 순서대로 하고, 끝나면 이 문서의 상태 표시를 [구축됨]으로 바꾼다.

1. **사용자**: AWS 계정 만들기(사업자 정보), 루트 MFA, IAM Identity Center 관리자 사용자, AWS Budgets 예산 알림(50·90·100%).
2. **사용자**: 도메인 `matfollow.com`·`matfollow.kr` 등록(국내 등록처, 자동 갱신·이전 잠금), 네임서버를 Route 53으로.
3. Terraform 상태 버킷(`matfollow-tfstate`)과 `matfollow-terraform` OIDC 역할을 손으로 한 번 만든다. 이후 모든 자원은 Terraform으로 만든다.
4. VPC, 서브넷, 보안 그룹, 인터넷 게이트웨이.
5. RDS 인스턴스(4.3절), 파라미터 그룹(`pgaudit`, `pg_cron`, `rds.force_ssl`), DB 두 개와 역할, `revoke connect ... from public`, `pg_cron` 작업 등록.
6. ECR 저장소, 검사, 정리 규칙.
7. Secrets Manager 비밀 이름 만들기, 값은 손으로 넣기(DB 역할 비밀번호, M4의 OAuth, Mailgun).
8. IAM 역할(4.2절), GitHub OIDC 공급자, 저장소 변수.
9. ECS 클러스터, 작업 정의, 내부 ALB와 리스너(운영·시험), 서비스(블루/그린, 최소 1작업).
10. 첫 배포: 이미지 → `migrate` → 서비스 시작 → 연기 시험.
11. ACM 인증서(`us-east-1`), CloudFront(VPC 원본, 캐시·원본 요청 정책, apex 넘기기 함수), Route 53 레코드.
12. EventBridge Scheduler와 일회성 작업(4.5절), S3 버킷과 수명 주기·Object Lock(4.6절), CloudTrail, 로그 내보내기.
13. 가용성 검사와 알림([운영 매뉴얼 4장](operations-manual.md)).
14. **확인**: 되돌리기를 한 번 실제로 하고([되돌리기 안내서](../runbooks/rollback.md)), 백업 복원을 한 번 해 본다([DB 복구 안내서](../runbooks/restore-database.md)). M6 완료 기준이다.

## 부록 A. 공식 문서

| 주제 | 문서 |
| --- | --- |
| ECS 작업 네트워크(같은 작업의 localhost 통신) | [awsvpc network mode](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/task-networking-awsvpc.html) |
| ECS 작업 정의(컨테이너 의존·상태 검사) | [Task definition parameters for Fargate](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/task_definition_parameters.html) |
| ECS 블루/그린 배포 | [Amazon ECS blue/green deployments](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/deployment-type-blue-green.html) |
| ECS 작업 예약 | [Using EventBridge Scheduler to schedule ECS tasks](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/tasks-scheduled-eventbridge-scheduler.html) |
| CloudFront VPC 원본 | [Restrict access with VPC origins](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/private-content-vpc-origins.html) |
| CloudFront 요청 헤더(클라이언트 IP) | [Add CloudFront request headers](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/adding-cloudfront-headers.html) |
| RDS 확장 버전 | [Extension versions for RDS for PostgreSQL](https://docs.aws.amazon.com/AmazonRDS/latest/PostgreSQLReleaseNotes/postgresql-extensions.html) |
| RDS 백업·시점 복구 | [Introduction to backups](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/USER_WorkingWithAutomatedBackups.html), [Restoring to a specified time](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/USER_PIT.html) |
| RDS pg_cron | [Scheduling maintenance with pg_cron](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/PostgreSQL_pg_cron.html) |
| 개발자 DB 접속(포트 포워딩) | [Session Manager port forwarding to remote hosts](https://aws.amazon.com/blogs/mt/use-port-forwarding-in-aws-systems-manager-session-manager-to-connect-to-remote-hosts/) |
| GitHub Actions 인증 | [Configuring OpenID Connect in AWS](https://docs.github.com/actions/deployment/security-hardening-your-deployments/configuring-openid-connect-in-amazon-web-services) |
| 메일 인증 | [Mailgun domains](https://documentation.mailgun.com/docs/mailgun/user-manual/domains/), [Gmail sender guidelines](https://support.google.com/mail/answer/81126) |

## 부록 B. 문서화하면서 찾은 빈틈과 제안

이 문서를 쓰면서 설계와 저장소에 아직 정해지지 않은 점을 찾았다. 코드·인프라 변경은 이 문서에서 하지 않고, M6(또는 해당 마일스톤)에서 정해 결정 기록으로 남긴다. B1·B2·B5·B6·B7은 Google Cloud 기준 빈틈이었고 AWS로 옮기며 아래처럼 바뀌었다.

| 번호 | 빈틈 | 제안 | 정할 때 |
| --- | --- | --- | --- |
| B1 | (Google Cloud) IAM 사용자 이름에 `@`·`.`가 있어 `grant ... to ${app_role}`가 따옴표 없이 실패 | **없어짐.** 운영도 `matfollow_app` 같은 일반 역할 이름을 쓴다 | — |
| B2 | (Google Cloud) 마이그레이션 역할이 배포 계정의 IAM 사용자이면 배포 계정이 DB 소유 권한까지 가짐 | **없어짐.** `matfollow_owner` 비밀번호는 `migrate` 작업의 실행 역할만 읽는다(4.2절) | — |
| B3 | 지금 API는 시작할 때 Flyway를 돌린다(로컬은 의도대로). 운영은 작업이 마이그레이션한다 | **처리함.** `prod`·`preview` 프로필에 `spring.flyway.enabled: false`를 더했다([0017](../decisions/0017-admin-ids-uptime-target-and-deploy-migrations.md)). `migrate` 작업의 실행 방식은 M6 | M6 |
| B4 | `preview`·`prod` 프로필에 `server.address: 127.0.0.1`이 들어갔다. 상태 검사가 127.0.0.1에만 열린 사이드카에 닿아야 한다 | ECS 컨테이너 검사는 컨테이너 안에서 돌아 닿는다. 검사 명령에 쓸 도구가 이미지에 있는지만 M6에서 확인한다(4.4절) | M6 |
| B5 | (Google Cloud) 미리보기 리비전이 운영 서비스 계정으로 돌면 PR 코드가 운영 DB 권한을 가짐 | **없어짐.** 미리보기는 별도 서비스·실행 역할·비밀·DB 역할(7.3절) | — |
| B6 | RDS가 사설 서브넷에만 있어 개발자 PC에서 바로 닿지 않는다 | 필요할 때만 Session Manager 포트 포워딩으로 붙는다(대상: ECS Exec를 켠 작업 또는 그때만 켜는 작은 중계 인스턴스). 접속은 CloudTrail과 pgAudit에 남는다 | M6 |
| B7 | 권한 변경 기록 3년, 접속기록 2년 보관 요구 | CloudTrail과 pgAudit 로그를 Object Lock 버킷에 보낸다(4.6절, 운영 매뉴얼 9장). CloudWatch Logs 보관 기간만으로는 지울 수 있어 부족하다 | M6 |
| B8 | 설계에 DB 유지보수 창·삭제 방지·백업 시작 시각이 없다 | 4.3절 값으로 설정 | M6 |
| B9 | 외부 가용성 검사가 볼 "API 상태 확인" 주소가 정해지지 않았다(Actuator는 밖에 열지 않음) | **처리함.** 가용성 검사 대상은 `https://www.matfollow.com/api/v1/site-settings`(본문에 `"maintenance"` 포함 확인)로 정했다. 사용자가 지나는 길(CloudFront → ALB → ECS → DB)을 그대로 본다. CDN이 최대 5분 캐시하므로 알아채는 데 최대 5분 늦을 수 있다([0017](../decisions/0017-admin-ids-uptime-target-and-deploy-migrations.md)). 검사 자체는 M6에서 만든다 | M3·M6 |
| B10 | `mail-dispatch` 실행 간격이 없다. 권리자 요청은 "두 사람에게 바로 알림"이 기준이다 | 5분 간격으로 시작하고 비용·지연을 보고 조정 | M6 |
| B11 | Dependabot에 Terraform 공급자 갱신이 없다(`docker` 생태계는 결정 0026에서 더함) | Terraform을 더하는 PR에서 `terraform` 생태계를 함께 더한다 | M6 |
| B12 | 코드가 Google Cloud 기준이었다: 클라이언트 IP 헤더(`X-Fah-Client-Ip`), Cloud Logging 전용 로그 형식, `matfollow.observability.gcp-project-id` | **처리함.** `matfollow.client-ip.source: cloudfront`(`CloudFront-Viewer-Address`), Spring Boot 내장 ECS 로그 형식, GCP 설정 삭제([0025](../decisions/0025-hosting-on-aws.md)). 실제 IP가 오는지는 M6에서 확인(4.7절) | — |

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
| 2.0 | 2026-12-11 | 호스팅을 AWS로 바꿈(결정 0025): ECS Fargate·RDS·CloudFront VPC 원본·Terraform·OIDC 배포, 미리보기 환경 하나, 블루/그린 되돌리기, 부록 B를 AWS 기준으로 다시 씀 | Claude(요청: Jiyoon) |
| 2.1 | 2026-12-11 | API 코드를 AWS 기준으로 바꿈: 클라이언트 IP를 `CloudFront-Viewer-Address`로, 로그를 ECS 형식으로, `GOOGLE_CLOUD_PROJECT` 삭제(B12 처리함) | Claude(요청: Jiyoon) |
