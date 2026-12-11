# 배포 가이드 (Deployment Guide)

| 항목 | 내용 |
| --- | --- |
| 문서명 | 배포 가이드(Deployment Guide) |
| 버전 | 1.0 |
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
| 로컬·CI·운영 환경, AWS 자원과 권한, 환경 변수와 비밀 값, 이미지 빌드, 배포 흐름, DB 마이그레이션 규칙, 되돌리기, 첫 구축 순서 | 감시·로그·장애 대응·백업과 복구·정기 점검([운영 매뉴얼](operations-manual.md)), 시스템 구조와 설계 근거(아키텍처 설계서), 시험 절차(테스트 계획서) |

### 1.3 근거와 우선순위

- 결정 기록 [0002](../decisions/0002-monorepo-and-stack.md)·[0003](../decisions/0003-database-and-data-access.md)·[0004](../decisions/0004-authentication.md)·[0007](../decisions/0007-code-format-and-ci-gates.md)·[0008](../decisions/0008-database-roles-and-local-db.md)·[0010](../decisions/0010-phase1-schema-migration.md)·[0025](../decisions/0025-container-images.md)·[0005](../decisions/0005-hosting-on-aws.md)(AWS 호스팅: 오픈 전 EC2 한 대, 키운 뒤 ECS)
- AWS 공식 문서([부록 A](#부록-a-공식-문서))

결정 기록과 이 문서가 어긋나면 결정 기록이 맞다. 이 문서는 결정을 다시 정하지 않고 실행 방법을 적는다.

### 1.4 구축 상태 표시

AWS 인프라는 관리자 입력 도구(개발 3단계)가 나온 뒤의 가벼운 배포(M6)에서 Terraform으로 만든다([0005](../decisions/0005-hosting-on-aws.md)). 그래서 모든 항목에 지금 상태를 붙인다.

| 표시 | 뜻 |
| --- | --- |
| **[구축됨]** | 저장소에 있고 지금 동작한다. 명령을 그대로 실행할 수 있다 |
| **[계획 M6]** | 결정 기록으로 정해졌고 배포 PR(M6)에서 만든다. 이름·명령은 공식 문서로 확인한 예시이며, `infra/`에 실제 파일이 생기면 이 문서를 그 파일 기준으로 고친다 |
| **[키운 뒤]** | [0005](../decisions/0005-hosting-on-aws.md)의 "키우는 조건"이 오면 RDS·ECS로 옮길 때 한다. 절차는 옮기는 PR에서 이 문서에 더한다 |
| **[계획 이후]** | 개발 2단계 이후나 Phase 2(회원 기능을 열 때)에 만든다 |
| **[확인 필요]** | 공식 문서로 끝까지 확인하지 못해 M6에서 실제로 해 보고 정한다 |

### 1.5 용어

| 용어 | 뜻 |
| --- | --- |
| Compose 서비스 | `compose.yaml`에 적은 컨테이너 하나(`api`, `web`, `db`, `proxy`). 운영 서버도 로컬과 같은 방식으로 띄운다 |
| 네트워크 공간 공유 | `web`이 `network_mode: service:api`로 `api` 컨테이너와 같은 네트워크 공간을 쓰는 것. ECS 작업처럼 `127.0.0.1`로 서로 부른다 |
| 원본(origin) | CloudFront가 요청을 넘기는 곳. 여기서는 EC2의 `proxy` 컨테이너(`origin.matfollow.com`) |
| 연기 시험 | 배포 직후 핵심 경로 몇 개가 동작하는지만 보는 짧은 확인(smoke test) |
| 마이그레이션 역할 / 실행 역할 | 표를 소유하고 스키마를 바꾸는 DB 역할 / API가 쓰는, 권한이 제한된 DB 역할([0008](../decisions/0008-database-roles-and-local-db.md)) |
| OIDC 페더레이션 | GitHub Actions가 키 없이 짧게 쓰는 토큰으로 AWS IAM 역할을 받는 방식 |
| SSM | AWS Systems Manager. 여기서는 서버 접속(Session Manager), 원격 명령(Run Command), 비밀 값(Parameter Store)에 쓴다 |

## 2. 전체 구성

```
사용자 브라우저
   │ HTTPS (www.matfollow.com)
   ▼
CloudFront (CDN, ACM 인증서, Cache-Control 기준 캐시)
   │ HTTPS로 origin.matfollow.com에 넘김. 쿠키는 __session만, 원본 확인용 비밀 헤더를 붙임
   ▼
EC2 t4g.medium 한 대 (서울 ap-northeast-2, 공개 서브넷, 보안 그룹은 CloudFront에서 오는 443만)
 ┌──────────────── Docker Compose ─────────────────┐
 │ proxy: TLS 종료(Let's Encrypt, Route 53 DNS 검증), │
 │        비밀 헤더 확인 → web:8080                    │
 │ ┌── 같은 네트워크 공간 ──────────────────────┐    │
 │ │ web: Nuxt 4 (8080)                          │    │
 │ │   ▼ http://127.0.0.1:8081/api               │    │
 │ │ api: Spring Boot 4.2 (127.0.0.1:8081만)      │    │
 │ └──────────────────┬──────────────────────────┘    │
 │                    ▼ db:5432 (Compose 네트워크 안)    │
 │ db: PostgreSQL 18 + PostGIS 3.6 (EBS 볼륨)          │
 └─────────────────────────────────────────────────────┘
systemd 타이머 ──▶ 매일 pg_dump → S3 · Data Lifecycle Manager ──▶ 매일 EBS 스냅숏
SSM Parameter Store (비밀 값) · ECR (이미지) · S3 (백업, 감사 기록)
CloudWatch Logs · 지표 · 알림 · CloudTrail (관측과 감사) · Route 53 (DNS, 가용성 검사)
GitHub Actions (CI, 배포) · Terraform (인프라 정의)
```

관리하는 곳은 AWS와 GitHub 두 곳이다([0005](../decisions/0005-hosting-on-aws.md)). 메일은 Amazon SES로 보낸다.

| 구성 요소 | 상태 | 근거·공식 문서 |
| --- | --- | --- |
| 모노레포(`api/`, `web/`, `infra/`, `docs/`) | [구축됨] | [0002](../decisions/0002-monorepo-and-stack.md) |
| CI(형식·린트·타입·시험·비밀 값 검사) | [구축됨] | [`.github/workflows/ci.yml`](../../.github/workflows/ci.yml), [0007](../decisions/0007-code-format-and-ci-gates.md) |
| 로컬 DB(PostgreSQL 18 + PostGIS 3.6) | [구축됨] | [`compose.yaml`](../../compose.yaml), [0008](../decisions/0008-database-roles-and-local-db.md) |
| Flyway 마이그레이션(Phase 1 표 35개) | [구축됨] | [0010](../decisions/0010-phase1-schema-migration.md) |
| API 운영 기본기: `prod` 프로필, 127.0.0.1 바인딩, ECS 형식 JSON 로그, CloudFront 클라이언트 IP, W3C `traceparent` 추적, Actuator liveness·readiness | [구축됨] | [0011](../decisions/0011-api-modules-and-operations-baseline.md) |
| 컨테이너 이미지(`web`, `api`), Compose `app` 프로필 | [구축됨] | 이 문서 6.2절, [0025](../decisions/0025-container-images.md) |
| 운영 Compose 파일, EC2, CloudFront, ECR, S3 | [계획 M6] | 이 문서 4장·7장 |
| Terraform 정의(`infra/terraform/`) | [계획 M6] | [0005](../decisions/0005-hosting-on-aws.md) |
| 배포 워크플로(`deploy.yml`) | [계획 M6] | 이 문서 7장 |
| 가짜 OIDC 공급자(로컬 로그인) | [구축됨] | `./mvnw -pl api spring-boot:test-run` |

## 3. 환경

| 환경 | 웹 | API | DB | 상태 |
| --- | --- | --- | --- | --- |
| 로컬 | 개발자 PC(`npm run dev`) 또는 Compose `app` 프로필 | 개발자 PC(`local` 프로필, 포트 8081) 또는 Compose | Docker `postgis/postgis:18-3.6`(`compose.yaml`). 시험은 Testcontainers로 매번 새 DB | [구축됨] |
| CI | GitHub Actions(빌드, 이미지 연기 시험) | GitHub Actions(`./mvnw verify`) | Testcontainers, 로컬과 같은 이미지 | [구축됨] |
| 운영 | CloudFront → EC2의 `proxy` → `web` | 같은 서버의 `api`(`prod` 프로필) | 같은 서버의 `db` 컨테이너, `matfollow` DB | [계획 M6] |

미리보기 환경은 두지 않는다. 확인은 로컬 Compose `app` 프로필로 한다([0005](../decisions/0005-hosting-on-aws.md)). Spring 프로필은 `local`·`prod`를 쓴다. `prod`는 `server.address: 127.0.0.1`과 JSON 로그를 켠다([구축됨], [0011](../decisions/0011-api-modules-and-operations-baseline.md)).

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
- 웹·API까지 운영과 같은 컨테이너 이미지로 띄우려면 `docker compose --profile app up -d --build`를 쓰고 `http://localhost:3000`을 연다. API는 `local` 프로필로 Compose의 DB에 붙는다. 이미지 확인은 `infra/docker/smoke-test.sh`(CI와 같음)로 한다([0025](../decisions/0025-container-images.md)).
- 웹은 `/api`를 Spring으로 넘긴다(Nitro 프록시, `NUXT_API_BASE`). 로컬 로그인은 시험용 가짜 OIDC 공급자로 확인한다(5.1절).

## 4. AWS 자원 [계획 M6]

### 4.1 계정과 이름

AWS 계정 하나에 운영만 둔다. 계정은 서버가 필요해지는 날(관리자 입력 도구가 나올 때) 만든다. 새 계정 크레딧(최대 200달러, 6개월)이 가입 날부터 줄어들기 때문이다([0005](../decisions/0005-hosting-on-aws.md)). 모든 자원은 Terraform으로 만들고 콘솔에서 손으로 바꾸지 않는다. 아래 이름은 이 문서의 기준 이름이며, M6에서 바꾸면 이 표를 함께 고친다.

| 자원 | 이름(예시) | 설정 |
| --- | --- | --- |
| 리전 | `ap-northeast-2`(서울) | 모든 자원. CloudFront는 전 세계, CloudFront용 ACM 인증서만 `us-east-1` |
| VPC | `matfollow-vpc` | 공개 서브넷 하나, 인터넷 게이트웨이. NAT 게이트웨이·사설 서브넷은 두지 않는다 |
| EC2 | `matfollow-app` | `t4g.medium`(2 vCPU·4GiB), Amazon Linux 2023 ARM64, gp3 30GB(암호화), IMDSv2만, 탄력적 IP 하나. 상태 검사 실패 시 자동 복구 알림 동작 |
| 보안 그룹 | `matfollow-app-sg` | 들어오는 것: AWS 관리형 접두사 목록 `com.amazonaws.global.cloudfront.origin-facing`의 443만. SSH(22)는 열지 않는다. 나가는 것: 모두(카카오·Google 로그인, SES, ECR, Let's Encrypt) |
| ECR | `matfollow/web`, `matfollow/api` | 올릴 때 기본 취약점 검사, 태그 변경 금지(immutable), 최근 20개만 남기는 정리 규칙 |
| S3 | `matfollow-db-dumps`, `matfollow-audit-logs`, `matfollow-tfstate`(Phase 2에 `matfollow-tiles`) | 4.5절. 모두 공개 차단, 기본 암호화 |
| CloudFront | 배포 하나, 대체 도메인 `www.matfollow.com`, `matfollow.com` | 4.6절 |
| Route 53 | 호스팅 영역 `matfollow.com` | `www`·apex는 CloudFront 별칭, `origin`은 탄력적 IP의 A 레코드 |
| SSM Parameter Store | `/matfollow/prod/*` | `SecureString`(표준 등급, AWS 관리 키). 5장 |
| CloudWatch Logs | `/matfollow/web`, `/matfollow/api`, `/matfollow/db`, `/matfollow/proxy`, `/matfollow/ssm-sessions` | 보관 30일. 운영 매뉴얼 5장 |

### 4.2 서버 안의 구성

운영 Compose 파일(`infra/ec2/compose.prod.yaml`, M6)은 로컬 `compose.yaml`의 이미지와 설정을 따르되 아래가 다르다.

| 서비스 | 운영 설정 | 이유 |
| --- | --- | --- |
| `proxy` | 443만 서버 밖으로 연다. `origin.matfollow.com` 인증서를 Let's Encrypt에서 Route 53 DNS 검증으로 받는다. CloudFront가 붙인 원본 확인 헤더(`X-Origin-Verify`, 값은 Parameter Store)가 없거나 다르면 403. 받은 요청을 `api:8080`(=`web`의 8080)으로 넘긴다 | 보안 그룹이 CloudFront만 받아 HTTP 검증을 쓸 수 없다. 접두사 목록은 다른 사람의 CloudFront 배포도 포함하므로 헤더로 한 번 더 막는다. 쓸 프록시(Caddy + Route 53 플러그인 등)는 M6에서 정한다 [확인 필요] |
| `api` | `SPRING_PROFILES_ACTIVE=prod`, 포트를 밖에 열지 않는다. 상태 검사는 지금 `compose.yaml`의 readiness 검사 그대로 | `prod` 프로필이 `127.0.0.1:8081`에만 연다 |
| `web` | `network_mode: service:api`, `depends_on: api(service_healthy)` | ECS 작업과 같이 `127.0.0.1:8081`로 API를 부른다. `NUXT_API_BASE` 기본값을 그대로 쓴다 |
| `db` | `postgis/postgis:18-3.6`, 데이터는 `/var/lib/postgresql`의 이름 있는 볼륨(EBS 위), 포트를 밖에 열지 않는다. 처음 한 번 역할 스크립트로 `matfollow_owner`·`matfollow_app`을 만들고 비밀번호는 Parameter Store 값 | 로컬과 같은 이미지·역할([0008](../decisions/0008-database-roles-and-local-db.md)) |
| 모든 서비스 | `restart: unless-stopped`, 로그 드라이버 `awslogs`(로그 그룹은 4.1절), 이미지 태그는 커밋 SHA(`IMAGE_TAG`) | 서버가 다시 켜지면 저절로 뜬다 |

- Docker와 Compose 플러그인, CloudWatch 에이전트(메모리·디스크 지표), SSM 에이전트(Amazon Linux 2023 기본 포함)는 서버를 처음 만들 때 사용자 데이터 스크립트로 설치한다.
- 서버의 IAM 역할(`matfollow-app-instance`)은 4.3절에 있다. 액세스 키를 서버에 두지 않는다.
- PostgreSQL 설정은 이미지 기본값에서 `shared_buffers`(메모리의 약 25%인 1GB)와 `max_connections`(기본 100)만 정한다. 마이너 버전은 이미지 태그를 올리는 Dependabot PR로 올린다.

### 4.3 IAM 역할과 권한

사람은 루트 계정을 쓰지 않고(루트는 MFA를 켜고 잠가 둔다), IAM Identity Center 사용자로 들어온다. 사람 계정은 모두 MFA를 켠다. 앱과 배포는 아래 역할만 쓰고 장기 액세스 키를 만들지 않는다.

| 역할 | 쓰는 곳 | 주는 권한(최소) |
| --- | --- | --- |
| `matfollow-app-instance` | EC2 서버(인스턴스 프로필) | `AmazonSSMManagedInstanceCore`, ECR 읽기, CloudWatch Logs 쓰기·에이전트 지표, `/matfollow/prod/*` 파라미터 읽기, `matfollow-db-dumps` 버킷 쓰기, Route 53의 `_acme-challenge.origin` 레코드만 바꾸기, SES 발송(메일을 붙일 때) |
| `matfollow-deployer` | GitHub Actions(OIDC) | ECR 올리기, `matfollow-app` 서버에 정해진 SSM 문서로만 `ssm:SendCommand`, 그 결과 읽기 |
| `matfollow-terraform` | 인프라 PR을 합칠 때 Terraform 실행(OIDC) | 이 계정의 matfollow 자원 관리. 운영 배포 역할과 나눈다 |

### 4.4 정기 작업 [계획 M6]

| 작업 | 하는 일 | 실행 | 상태 |
| --- | --- | --- | --- |
| `db-dump` | `pg_dump --format=custom --filter=infra/backup/pg-dump-filter.txt`로 `app`·`auth` 스키마와 확장을 덤프해 `matfollow-db-dumps` 버킷에 올림. 운영자 패스키는 담고, 로그인 세션 표는 구조만 담고 데이터는 뺀다([0018](../decisions/0018-backup-scope-includes-passkeys.md)) | 서버의 systemd 타이머, 매일 04:30 KST. `db` 컨테이너의 같은 메이저 `pg_dump`를 쓴다 | [계획 M6] |
| EBS 스냅숏 | 서버 디스크 전체 | Data Lifecycle Manager, 매일, 7개 보관 | [계획 M6] |
| 만료 세션 정리 | `auth.spring_session`의 만료 행 삭제 | API 안의 Spring Session JDBC 정리 작업(기본 1분마다). `cleanup-cron: "-"`를 지운다 | [계획 M6] |
| `mail-dispatch` | `mail_outbox`의 대기 행을 SES로 보내고(실패하면 2^시도분 뒤, 10번이면 `failed`), 보낸 행은 5일 뒤 지움(POL-PRIV-04). 매일 04:30에 지난 행 정리 | API 안의 예약 작업(`MailDispatcher`), 5분 간격(부록 B10) | 코드 [구축됨 M11], 운영 [계획 M6] |
| 회신 이메일 정리 | `inquiries.reply_email`의 보관 날짜가 지난 값을 지움(처리 완료 + 5일, POL-PRIV-04) | API 안의 예약 작업(`InquiryService`), 매일 04:40 | 코드 [구축됨 M11] |
| `license-sync` | 공공데이터포털 인허가(일반음식점·휴게음식점·제과점)를 받아 관리번호로 넣거나 고치고, 연결된 가게의 영업 상태 이력과 직접 등록 가게의 연결 후보를 만든다. 결과는 `sync_runs`, 실패는 운영 알림 메일(`job_failed`). 인증키가 없으면 건너뛴다([0035](../decisions/0035-license-sync-and-dashboard.md)) | API 안의 예약 작업(`LicenseJobs`), 매일 05:10 KST(`MATFOLLOW_LICENSE_CRON`). 관리자 화면 [정기 작업]에서 지금 돌리기 | 코드 [구축됨 M13], 운영 [계획 M6] |
| 매일 요약 메일 | 오늘 할 일 숫자(입력 대기, 기한 넘긴 문의, 폐업 확인, 연결 후보, 실패한 작업·메일 등)를 운영 알림 주소로 보냄(`daily_summary`) | API 안의 예약 작업(`DashboardService`), 매일 08:00 KST(`MATFOLLOW_MAIL_DAILYSUMMARYCRON`) | 코드 [구축됨 M13] |
| `tiles-build` | 영업 중인 전국 식당 PMTiles 생성 | 그때 정함 | [계획 이후] Phase 2 |

- 서버가 한 대라 API 안의 예약 작업이 두 번 돌지 않는다. 서버를 늘릴 때(키운 뒤) ShedLock 같은 잠금을 붙이거나 별도 작업으로 옮긴다([0005](../decisions/0005-hosting-on-aws.md)).
- 예약 시각은 `Asia/Seoul` 기준으로 적고, DB에는 모두 UTC(`timestamptz`)로 저장한다.
- 작업은 여러 번 돌려도 결과가 같게(멱등) 만든다.

### 4.5 S3

| 버킷 | 담는 것 | 보관 |
| --- | --- | --- |
| `matfollow-db-dumps` | 매일 `pg_dump` 결과 | 일별 30일, 월별 12개월(수명 주기 규칙). 3-2-1 백업 원칙의 "다른 한 벌". 버전 관리 켬 |
| `matfollow-audit-logs` | CloudTrail 기록, Session Manager 세션 기록, `admin_audit_logs` 매일 백업 | Object Lock(규정 준수 모드). 접속기록 2년 이상, 권한 기록 3년 |
| `matfollow-tiles` | PMTiles 지도 파일 | Phase 2. CloudFront 원본(원본 접근 제어), 부분 요청 지원 |
| `matfollow-tfstate` | Terraform 상태 | 버전 관리 켬, 공개 차단. 상태 잠금도 이 버킷으로 한다 |

### 4.6 CloudFront와 도메인

- 원본: `origin.matfollow.com`, HTTPS만, 원본 사용자 지정 헤더 `X-Origin-Verify`(비밀 값). EC2 보안 그룹은 CloudFront 원본용 관리형 접두사 목록만 받는다([CloudFront 접두사 목록](https://docs.aws.amazon.com/vpc/latest/userguide/working-with-aws-managed-prefix-lists.html)).
- 캐시 정책: 원본의 `Cache-Control`을 따른다(최소 TTL 0). 캐시 키에 `__session` 쿠키를 넣어 로그인한 응답이 남에게 가지 않게 한다. 공개 페이지는 쿠키를 만들지 않으므로 대부분 같은 키로 캐시된다([0013](../decisions/0013-api-conventions-and-errors.md)의 공개 캐시 규칙 그대로).
- 원본 요청 정책: 쿠키는 `__session`만, 헤더는 `Host`, `Origin`, `Accept-Language`와 `CloudFront-Viewer-Address`(클라이언트 IP, [CloudFront 헤더](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/adding-cloudfront-headers.html))를 넘긴다. 세션 쿠키 이름 `__session`은 그대로 둔다([0004](../decisions/0004-authentication.md)).
- 원본 응답 시간 제한은 60초로 둔다(기본 30초).
- 요금: 처음에는 종량제로 쓴다. AWS 무료 플랜 계정은 CloudFront 무료 요금제를 쓸 수 없다. 유료 플랜으로 바꾼 뒤 무료 요금제(월 요청 100만, 전송 100GB, WAF 규칙 5개)로 옮길지 정한다. 무료 요금제는 사용자 지정 원본 요청 정책을 막으므로 `CloudFront-Viewer-Address`를 넘기는 관리형 정책으로 충분한지 그때 확인한다([CloudFront 요금제](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/flat-rate-pricing-plan.html)) [확인 필요].
- 응답 헤더 정책: 관리형 `SecurityHeadersPolicy`를 붙여 HSTS(`Strict-Transport-Security`)를 더한다. 나머지 보안 헤더(CSP `frame-ancestors`, `X-Frame-Options` 등)는 Nuxt가 이미 붙인다([0027](../decisions/0027-web-security-headers-and-ipv6-rate-limit-key.md)).
- 인증서: CloudFront용 ACM 인증서는 `us-east-1`에서 DNS 검증으로 받는다. 자동 갱신된다.
- `matfollow.com`(apex)은 Route 53 별칭 레코드로 CloudFront에 보내고, CloudFront Functions로 `https://www.matfollow.com`에 301로 넘긴다.
- 도메인은 국내 등록처에서 관리하고(세금계산서), 네임서버만 Route 53으로 넘긴다. 자동 갱신과 이전 잠금을 켠다.
- [확인 필요] `CloudFront-Viewer-Address`가 `proxy`와 Nuxt를 거쳐 Spring까지 그대로 오는지는 M6에서 실제 요청으로 확인한다(백로그 IDEA-025).

### 4.7 메일(Amazon SES) [코드 구축됨 M11, 계정 설정 계획 M6]

코드는 `matfollow.mail.provider=ses`(배포 프로필 기본)일 때 SES v2 `SendEmail`로 보낸다. 서버의 IAM 역할로 보내므로 API 키가 없다([0005](../decisions/0005-hosting-on-aws.md), [0033](../decisions/0033-inquiries-mail-and-events.md)). 인스턴스 역할에 `ses:SendEmail`을 발신 ID로 좁혀 준다.

- 발신 도메인은 하위 도메인(예: `mail.matfollow.com`)으로 본 도메인 평판과 나눈다. SES의 Easy DKIM CNAME 3개와 사용자 지정 MAIL FROM(SPF)을 Route 53에 넣는다([SES 도메인 인증](https://docs.aws.amazon.com/ses/latest/dg/creating-identities.html)).
- 새 계정의 SES는 샌드박스(확인한 주소에만 발송)라 운영 전에 프로덕션 접근을 요청한다.
- DMARC는 `_dmarc.matfollow.com`에 `v=DMARC1; p=none; rua=mailto:<보고 받을 주소>`로 시작해 보고서를 본 뒤 `quarantine`으로 올린다([Gmail 발신자 가이드라인](https://support.google.com/mail/answer/81126)).


## 5. 환경 변수와 비밀 값

원칙([CLAUDE.md](../../CLAUDE.md)):

- 비밀 값은 저장소에 두지 않는다. 운영 비밀은 SSM Parameter Store `SecureString`(`/matfollow/prod/<이름>`)에만 둔다. 배포할 때 서버가 이 경로를 읽어 `/opt/matfollow/.env`(root 소유, 권한 600)를 새로 만들고 Compose가 읽는다. Terraform 코드와 상태에 비밀 값을 적지 않는다(이름만 만들고 값은 콘솔이나 CLI로 넣는다).
- 비밀이 아닌 설정은 운영 Compose 파일에 둔다.
- 로컬은 `.env`(커밋하지 않음)를 쓰고, [`.env.example`](../../.env.example)에 이름과 설명만 적는다.
- 앱 설정은 `matfollow.*` 하나의 `MatfollowProperties`로 묶어 시작할 때 검증한다. 값이 규칙에 맞지 않으면 앱이 뜨지 않는다([구축됨], [0011](../decisions/0011-api-modules-and-operations-baseline.md)).

아래 표는 지금까지 정해진 값이다. 이름은 Spring Boot 환경 변수 바인딩 규칙(점은 `_`, 대시는 빼고 대문자)과 Nuxt `runtimeConfig` 규칙(`NUXT_`, 공개 값은 `NUXT_PUBLIC_`)을 따른다. 정확한 이름은 해당 마일스톤에서 코드와 함께 확정하고, 확정되면 이 표를 고친다.

### 5.1 API(`api` 컨테이너)

| 이름 | 예시·설명 | 비밀 | 환경 | 상태 |
| --- | --- | --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | `local` / `prod` | 아니요 | 전체 | [구축됨] |
| `SPRING_HTTP_CLIENTS_CONNECTTIMEOUT` / `SPRING_HTTP_CLIENTS_READTIMEOUT` | 외부 HTTP 시간 제한(Spring Boot 표준 `spring.http.clients.*`). 기본 2초 / 5초(`application.yml`). 바꿀 때만 넣는다([0013](../decisions/0013-api-conventions-and-errors.md)) | 아니요 | 전체 | [구축됨] |
| `SPRING_DATASOURCE_URL` | 로컬: `jdbc:postgresql://localhost:5432/matfollow`(`application-local.yml`에 있음). 운영: `jdbc:postgresql://db:5432/matfollow`(같은 서버의 Compose 네트워크 안, 밖에 열지 않음) | 아니요 | 전체 | 로컬 [구축됨], 운영 [계획 M6] |
| `SPRING_DATASOURCE_USERNAME` | 로컬·운영 `matfollow_app` | 아니요 | 전체 | 로컬 [구축됨], 운영 [계획 M6] |
| `SPRING_DATASOURCE_PASSWORD` | 실행 역할 비밀번호. 로컬은 `application-local.yml`의 로컬 전용 값 | **예** | 운영 | [계획 M6] |
| `SPRING_DATASOURCE_HIKARI_MAXIMUMPOOLSIZE` | `10`(서버 한 대, 운영 매뉴얼 4.4절) | 아니요 | 운영 | [계획 M6] |
| `SPRING_FLYWAY_ENABLED` | 운영 API는 `false`가 `application-prod.yml`에 이미 있어 넣지 않는다. 마이그레이션 실행(7.1절)에만 `true`를 넣는다 | 아니요 | 마이그레이션 실행 | 프로필 값 [구축됨], 실행 [계획 M6] |
| `SPRING_FLYWAY_USER` / `SPRING_FLYWAY_PASSWORD` | 마이그레이션 역할 `matfollow_owner`와 그 비밀번호 | 비밀번호 **예** | 마이그레이션 실행 | [계획 M6] |
| `SPRING_FLYWAY_PLACEHOLDERS_APP_ROLE` | 실행 역할 이름. 운영 `matfollow_app` | 아니요 | 마이그레이션 실행 | 로컬 [구축됨], 운영 [계획 M6] |
| `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_KAKAO_CLIENTID` | 카카오 앱 REST API 키. 없으면 API가 시작하지 않는다 | 아니요 | 운영 | 설정 [구축됨], 값 [계획 M6] |
| `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_KAKAO_CLIENTSECRET` | 카카오 클라이언트 시크릿(토큰 요청 본문으로 보냄, `client_secret_post`) | **예** | 운영 | 설정 [구축됨], 값 [계획 M6] |
| `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_GOOGLE_CLIENTID` | Google OAuth 클라이언트 ID. 없으면 API가 시작하지 않는다 | 아니요 | 운영 | 설정 [구축됨], 값 [계획 M6] |
| `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_GOOGLE_CLIENTSECRET` | Google OAuth 클라이언트 시크릿 | **예** | 운영 | 설정 [구축됨], 값 [계획 M6] |
| `MATFOLLOW_LOGIN_BASEURL` | 로그인 콜백 주소의 앞부분. 운영은 `https://www.matfollow.com`이 `application-prod.yml`에 있어 넣지 않는다 | 아니요 | (바꿀 때만) | 설정 [구축됨] |
| `MATFOLLOW_LOGIN_PASSKEY_RPID` | 패스키 신뢰 당사자 ID(RP ID). 운영 `matfollow.com`은 `application-prod.yml`에 있어 넣지 않는다. 바꾸면 이미 등록한 패스키를 쓸 수 없다([0020](../decisions/0020-passkey-second-factor.md)) | 아니요 | (바꿀 때만) | 설정 [구축됨] |
| `MATFOLLOW_WEB_ORIGINS` | 화면 출처(쉼표로 여럿). 로그인 없는 쓰기(운영자 초대 확인 등)는 이 출처에서 온 요청만 받고, 패스키 허용 출처의 기본값이다([0022](../decisions/0022-operator-invitation-links.md)). 운영 `https://www.matfollow.com`은 `application-prod.yml`에 있다. 로컬 기본값은 `http://localhost:3000` | 아니요 | (바꿀 때만) | 설정 [구축됨] |
| `MATFOLLOW_COMMAND_NAME` | 일회용 관리 명령 이름(`bootstrap-owner`, `reset-passkeys`). 있으면 명령을 한 번 실행하고 끝난다. API 서비스에는 넣지 않는다 | 아니요 | 관리 명령 실행(10.4절) | 코드 [구축됨], 실행 [계획 M6] |
| `MATFOLLOW_COMMAND_PROVIDER`, `MATFOLLOW_COMMAND_SUBJECT`, `MATFOLLOW_COMMAND_NICKNAME` | 첫 소유자의 공급자(`kakao`·`google`), 그 공급자의 사용자 번호(`sub`, 개인 식별 값), 화면 이름. 실행할 때의 재정의로만 넣는다 | 아니요(개인 식별 값이라 저장소·서버 설정 파일에 두지 않음) | 관리 명령 실행(10.4절) | 코드 [구축됨], 실행 [계획 M6] |
| `MATFOLLOW_COMMAND_PUBLICID`, `MATFOLLOW_COMMAND_REASON` | 패스키를 초기화할 운영자의 공개 회원 번호와 사유(활동 기록) | 아니요 | 관리 명령 실행(10.4절) | 코드 [구축됨], 실행 [계획 M6] |
| `MATFOLLOW_LOGIN_RATELIMIT_MAXREQUESTS` / `MATFOLLOW_LOGIN_RATELIMIT_WINDOW` | 로그인 요청의 IP별 한도. 기본 `20` / `1m`(`LoginProperties`). 바꿀 때만 넣는다. 서버마다 따로 세므로 여러 대로 늘리면 실제 한도가 대수만큼 커진다([0026](../decisions/0026-login-rate-limit.md)) | 아니요 | (필요할 때) | 설정 [구축됨] |
| `MATFOLLOW_INQUIRY_TOKEN_KEY` | 개인정보 요청 본인 확인 링크의 서명 키(HMAC-SHA256, 32바이트 이상 무작위 값. 예: `openssl rand -base64 48`). 운영은 값이 없으면 API가 시작하지 않는다. 바꾸면 이미 보낸 확인 링크(24시간)는 쓸 수 없다([0033](../decisions/0033-inquiries-mail-and-events.md)) | **예** | 운영 | 설정 [구축됨 M11], 값 [계획 M6] |
| `MATFOLLOW_LICENSE_SERVICE_KEY` | 공공데이터포털 인허가 API 인증키(Decoding 키). Parameter Store SecureString으로 넣는다. 없으면 인허가 동기화를 건너뛴다([0035](../decisions/0035-license-sync-and-dashboard.md)) | **예** | 운영 | 설정 [구축됨 M13], 값 [계획 M6] |
| `MATFOLLOW_LICENSE_ENDPOINTS_GENERALRESTAURANT` / `..._RESTRESTAURANT` / `..._BAKERY` | 업종별 오퍼레이션 경로. 기본 `general_restaurants`·`rest_restaurants`·`bakeries`. 활용 신청 화면의 실제 경로와 다르면 넣는다(휴게음식점·제과점은 확인 필요) | 아니요 | (다를 때만) | 설정 [구축됨 M13] |
| `MATFOLLOW_LICENSE_CRON` / `MATFOLLOW_MAIL_DAILYSUMMARYCRON` | 인허가 동기화(기본 `0 10 5 * * *`)와 매일 요약 메일(기본 `0 0 8 * * *`) 시각, 서울 시간 | 아니요 | (바꿀 때만) | 설정 [구축됨 M13] |
| `MATFOLLOW_MAIL_FROM` | 보내는 주소. 기본 `no-reply@mail.matfollow.com`(SES에서 인증한 도메인) | 아니요 | (바꿀 때만) | 설정 [구축됨 M11] |
| `MATFOLLOW_MAIL_PROVIDER` | `log`(보내지 않고 제목만 로그) / `ses`. 운영 `ses`는 `application-prod.yml`에 있다 | 아니요 | (바꿀 때만) | 설정 [구축됨 M11] |
| `MATFOLLOW_INQUIRY_HOURLYLIMIT` / `MATFOLLOW_WEB_PUBLICWRITESPERMINUTE` | 제보·문의 서비스 전체 한 시간 한도(기본 60)와 로그인 없는 쓰기의 IP별 1분 한도(기본 30) | 아니요 | (바꿀 때만) | 설정 [구축됨 M11] |
| `MATFOLLOW_LOGIN_PASSKEY_ALLOWEDORIGINS` | 패스키를 받을 화면 주소(쉼표로 여럿). 넣지 않으면 `MATFOLLOW_WEB_ORIGINS`와 같다. 화면 출처와 다를 때만 넣는다 | 아니요 | (필요할 때) | 설정 [구축됨] |

운영자 로그인 설정([0019](../decisions/0019-operator-login-and-session.md)) [구축됨: 코드 / 계획 M6: 콘솔 등록]:

- 로그인 콜백 주소(카카오·Google 개발자 콘솔에 등록): 운영 `https://www.matfollow.com/api/login/oauth2/code/kakao`, `https://www.matfollow.com/api/login/oauth2/code/google`. Spring Security 기본 경로 앞에 `/api`를 붙여 Nuxt 프록시를 거친다(API 명세서 9.1).
- 요청하는 범위는 `openid`뿐이다. 카카오는 [내 애플리케이션] > [카카오 로그인]에서 OpenID Connect를 켜고, 동의 항목은 고르지 않는다. 클라이언트 시크릿은 켠다. Google은 OAuth 동의 화면에 추가 범위를 넣지 않는다.
- 발급자(`iss`)는 시작할 때 공급자에 묻지 않고 설정으로 확인한다: 카카오 `https://kauth.kakao.com`(`matfollow.login.issuer-uris.kakao`), Google은 Spring Security 기본값 `https://accounts.google.com`.
- 미리보기 환경은 두지 않는다([0005](../decisions/0005-hosting-on-aws.md)). 로컬은 `./mvnw -pl api spring-boot:test-run`이 시험용 가짜 OIDC 공급자와 함께 뜬다.
- 세션: `auth.spring_session`(Spring Session JDBC), 쿠키 `__session`(HttpOnly·Secure·SameSite=Lax), 30분 유휴(`spring.session.timeout`)·12시간 절대(`matfollow.login.absolute-timeout`). 만료 세션 행은 서버가 늘 켜져 있으므로 Spring Session JDBC의 내장 정리 작업으로 지운다([0005](../decisions/0005-hosting-on-aws.md)). 지금 `application.yml`의 `spring.session.jdbc.cleanup-cron: "-"`(끔)는 배포 PR에서 지운다 [계획 M6]. 정리 작업이 없어도 만료된 세션은 읽을 때 걸러진다.
- 패스키(2단계, [0020](../decisions/0020-passkey-second-factor.md)): 신뢰 당사자 ID는 운영 `matfollow.com`, 허용 출처는 `https://www.matfollow.com`이다. 패스키는 RP ID에 묶이므로 도메인을 바꾸면 운영자가 패스키를 다시 등록해야 한다. 저장은 `auth.user_entities`·`auth.user_credentials`(Spring Security 공식 표)이고, API 연결의 검색 경로에 `auth`를 더한다(`spring.datasource.hikari.data-source-properties.currentSchema: public,auth`, `application.yml`에 있어 넣지 않는다). 로컬은 `localhost`·`http://localhost:3000`.

### 5.2 웹(`web` 컨테이너)

| 이름 | 예시·설명 | 비밀 | 상태 |
| --- | --- | --- | --- |
| `PORT` / `HOST` | `8080` / `0.0.0.0`. 이미지에 기본값이 있다([0025](../decisions/0025-container-images.md)) | 아니요 | [구축됨] |
| `NUXT_API_BASE` | 브라우저의 `/api/**` 요청을 넘길 Spring 주소. 기본 `http://127.0.0.1:8081/api`(`web`이 `api`와 네트워크 공간을 함께 써서 그대로 닿는다, 4.2절). 리다이렉트는 따라가지 않고 브라우저에 돌려준다([0024](../decisions/0024-admin-login-screens.md)) | 아니요 | 설정 [구축됨], 배포 [계획 M6] |
| `NUXT_PUBLIC_SITE_URL` | `https://www.matfollow.com`. canonical, JSON-LD, sitemap.xml·robots.txt, 공유 링크, 네이버 지도 앱 주소의 `appname`에 쓴다 | 아니요 | 설정 [구축됨 M10] |
| `NUXT_PUBLIC_MAP_STYLE_URL` | 바탕 지도 MapLibre 스타일 JSON 주소. 기본 OpenFreeMap positron. 직접 만든 PMTiles 스타일(`pmtiles://` 소스)도 받는다([0032](../decisions/0032-public-web-screens.md)) | 아니요 | 설정 [구축됨 M10] |
| `NUXT_PUBLIC_MAP_STYLE_DARK_URL` | 어두운 화면 모드의 스타일 주소. 기본 OpenFreeMap dark. 비우면 밝은 스타일을 쓴다 | 아니요 | 설정 [구축됨 M10] |


### 5.3 서버와 정기 작업

| 이름 | 설명 | 비밀 | 상태 |
| --- | --- | --- | --- |
| `IMAGE_TAG` | 띄울 이미지의 커밋 SHA. 배포 명령이 넣는다 | 아니요 | [계획 M6] |
| `POSTGRES_PASSWORD`, 앱 역할 비밀번호 | `db` 컨테이너 첫 실행과 역할 스크립트가 쓴다 | **예** | [계획 M6] |
| `ORIGIN_VERIFY_SECRET` | CloudFront가 붙이는 `X-Origin-Verify` 값. `proxy`가 확인한다 | **예** | [계획 M6] |
| `DB_DUMP_BUCKET` | `matfollow-db-dumps` | 아니요 | [계획 M6] |
| `MATFOLLOW_LICENSE_SERVICE_KEY` | 공공데이터포털 인허가 API 인증키(Decoding 키). 없으면 매일 동기화를 건너뛰고 지금 돌리기는 422로 막는다([0035](../decisions/0035-license-sync-and-dashboard.md)) | **예** | 코드 [구축됨 M13], 값 [계획 M6] |

### 5.4 GitHub Actions

| 이름 | 종류 | 설명 | 상태 |
| --- | --- | --- | --- |
| `AWS_REGION` | 저장소 변수(Variables) | `ap-northeast-2` | [계획 M6] |
| `AWS_DEPLOY_ROLE_ARN` | 저장소 변수 | `arn:aws:iam::<계정>:role/matfollow-deployer`. 비밀이 아니다 | [계획 M6] |
| `AWS_TERRAFORM_ROLE_ARN` | 저장소 변수 | `arn:aws:iam::<계정>:role/matfollow-terraform` | [계획 M6] |
| `APP_INSTANCE_ID` | 저장소 변수 | 배포 명령을 보낼 EC2 인스턴스 ID | [계획 M6] |

액세스 키를 만들지 않는다. GitHub 저장소 비밀(Secrets)에 AWS 자격을 넣지 않는다.

## 6. 빌드

### 6.1 지금 있는 빌드 [구축됨]

| 대상 | 명령 | 결과 |
| --- | --- | --- |
| API | `./mvnw verify` | Spotless 형식 검사 → 컴파일 → Testcontainers 시험 → `api/target/*.jar` |
| 웹 | `cd web && npm ci && npm run build` | `web/.output/`(Nitro 서버, `node .output/server/index.mjs`로 실행) |

### 6.2 컨테이너 이미지 [구축됨: `web`·`api` / 계획 M6: 레지스트리]

운영 이미지는 ARM64(Graviton)로 빌드한다.

| 이미지 | Dockerfile(빌드 맥락) | 기반 | 핵심 | 상태 |
| --- | --- | --- | --- | --- |
| `api` | `api/Dockerfile`(저장소 루트) | 빌드 `eclipse-temurin:25-jdk-noble`, 실행 `eclipse-temurin:25-jre-noble` | Maven Wrapper로 jar를 만들고 계층으로 풀어 담는다. 빌드 중 연습 실행으로 AOT 캐시(`app.aot`)를 만들고 `-XX:AOTCache`로 실행한다. UID 10001, 포트 8081, `-XX:MaxRAMPercentage=75`. 마이그레이션과 관리 명령도 이 이미지로 돈다 | [구축됨] |
| `web` | `web/Dockerfile`(`web/`) | `node:24-trixie-slim`(`web/.nvmrc`와 같은 메이저) | `npm ci && nuxt build` 후 `.output/`만 담는다. `PORT=8080`, `HOST=0.0.0.0`, UID 1000 | [구축됨] |

```bash
docker build -f api/Dockerfile -t matfollow-api .
docker build -t matfollow-web web
# 운영(Graviton)용: docker buildx build --platform linux/arm64 ...
```

규칙:

- 기반 이미지는 `태그@sha256:digest`로 고정하고 Dependabot `docker` 생태계(`/api`, `/web`)가 올린다. 모두 `linux/amd64`·`linux/arm64` 이미지다.
- 서버에서 `api`의 메모리는 Compose `mem_limit`(예: 1.5GB)로 정하고 JVM은 그 75%를 쓴다. `web`·`db`도 한도를 둔다. 실제 값은 M6에서 측정해 정한다 [확인 필요].
- 컨테이너는 root가 아닌 숫자 UID로 돈다. CI `컨테이너 이미지` 작업이 `infra/docker/smoke-test.sh`로 빌드·실행·root 여부를 확인한다([0025](../decisions/0025-container-images.md)).
- 태그는 Git 커밋 SHA. `latest`는 쓰지 않는다. ECR 저장소는 태그 변경 금지로 둔다. [계획 M6]
- 빌드마다 SBOM을 만든다: API는 CycloneDX Maven 플러그인, 웹은 `npm sbom`. 이미지와 함께 보관한다. [계획 M6]
- ECR 기본 검사(올릴 때)를 켠다. [계획 M6]

## 7. 배포

### 7.1 배포 흐름 [계획 M6]

`main`에 PR을 합치면 GitHub Actions의 `deploy.yml`이 아래를 순서대로 한다. 어느 단계든 실패하면 거기서 멈추고, 서버는 직전 이미지로 계속 돈다.

```
1. CI 통과 확인(ci.yml의 "CI 통과")
2. OIDC로 matfollow-deployer 역할을 받음(액세스 키 없음)
3. ARM64 이미지 빌드 → ECR에 커밋 SHA 태그로 올림
4. SSM Run Command로 서버에 배포 스크립트(infra/ec2/deploy.sh)를 보냄. 서버에서:
   a. Parameter Store에서 .env를 새로 만듦, ECR 로그인, 새 이미지 받기
   b. 마이그레이션: api 이미지를 matfollow_owner와 SPRING_FLYWAY_ENABLED=true로 한 번 실행, 종료 코드 0 확인
   c. IMAGE_TAG=<SHA> docker compose up -d (바뀐 컨테이너만 다시 뜸)
   d. 연기 시험: 서버 안에서 화면 첫 페이지와 GET /api/v1/site-settings가 200인지
   e. 실패하면 직전 IMAGE_TAG로 다시 up하고 실패로 끝냄
5. 배포 기록(커밋 SHA, 직전 SHA)을 작업 요약과 서버의 /opt/matfollow/deployments.log에 남김
```

명령 예시(공식 문서 기준, M6에서 `deploy.yml`에 맞춰 고친다):

```bash
# GitHub Actions에서
aws ssm send-command --instance-ids "$APP_INSTANCE_ID" \
  --document-name AWS-RunShellScript \
  --parameters commands="/opt/matfollow/deploy.sh $GITHUB_SHA" \
  --query 'Command.CommandId' --output text
aws ssm wait command-executed --command-id <ID> --instance-id "$APP_INSTANCE_ID"
aws ssm get-command-invocation --command-id <ID> --instance-id "$APP_INSTANCE_ID" --query 'Status'   # Success여야 함
```

- 컨테이너를 바꾸는 동안 30초가량 응답이 끊길 수 있다([0005](../decisions/0005-hosting-on-aws.md)의 나쁜 점). 사용자가 적은 시간에 합친다.
- 서버 설정(Compose 파일, 배포 스크립트, systemd 타이머)은 저장소 `infra/ec2/`에 두고 배포 스크립트가 서버로 복사한다. 서버에서 손으로 고치지 않는다.
- 연기 시험은 공개 API `GET /api/v1/site-settings`가 DB를 읽으므로 API와 DB 연결을 함께 확인한다. Actuator는 밖에 열지 않는다.
- 워크플로 권한: 배포 작업에만 `id-token: write`를 주고 나머지는 `contents: read`다. 외부 액션은 커밋 SHA로 고정한다([0007](../decisions/0007-code-format-and-ci-gates.md)).
- `matfollow-deployer` 역할의 신뢰 정책은 GitHub 발급자(`token.actions.githubusercontent.com`)를 믿되, `aud`는 `sts.amazonaws.com`, `sub`는 `repo:jshin1308/matfollow:ref:refs/heads/main`으로 건다. 운영 배포는 `main`에서만 허용한다([GitHub OIDC와 AWS](https://docs.github.com/actions/deployment/security-hardening-your-deployments/configuring-openid-connect-in-amazon-web-services)).
- ARM64 이미지는 GitHub의 ARM 실행기나 QEMU로 빌드한다. 어느 쪽이 빠르고 싼지는 M6에서 정한다 [확인 필요].

### 7.2 DB 마이그레이션 규칙 [구축됨: 규칙 / 계획 M6: 실행]

- 앞으로만 간다. 적용한 파일은 고치지 않는다([0003](../decisions/0003-database-and-data-access.md)).
- 마이그레이션은 새 컨테이너가 뜨기 전에 돌아, 잠깐이지만 옛 코드가 새 스키마에서 돈다. 되돌리기(8장)도 옛 코드를 새 스키마에서 돌린다. 그래서 마이그레이션은 옛 코드가 계속 돌 수 있는 추가형만 한다.
- 열·표를 지우거나 이름을 바꿀 때는 두 번의 배포로 나눈다: ① 새 열 추가 + 코드가 둘 다 읽음 → ② 옛 열 삭제.
- 새 표에는 실행 역할 권한을 같은 마이그레이션에서 준다([0008](../decisions/0008-database-roles-and-local-db.md)). 빠뜨리면 `AppRolePrivilegeTests`가 실패한다.
- 되돌리기는 새 마이그레이션으로만 한다. Flyway `undo`는 쓰지 않는다.
- 운영 API는 시작할 때 Flyway를 돌리지 않는다(`prod` 프로필의 `spring.flyway.enabled: false` [구축됨], `ProfileConfigTests`가 확인). 마이그레이션은 7.1의 b단계만 한다. 실행 역할은 표를 만들 권한이 없어 어차피 실패한다([0017](../decisions/0017-admin-ids-uptime-target-and-deploy-migrations.md)).

## 8. 되돌리기 [계획 M6]

### 8.1 앱 되돌리기

웹과 API는 같은 커밋 SHA로 함께 되돌아간다. 이전 이미지가 ECR에 남아 있으므로 새로 빌드하지 않는다.

- GitHub Actions에서 `deploy.yml`을 손으로 실행하며 되돌릴 SHA를 넣는다(`workflow_dispatch` 입력). 마이그레이션은 이미 적용된 것이라 건너뛴다.
- 급하면 Session Manager로 서버에 들어가 직접 한다.

```bash
tail -5 /opt/matfollow/deployments.log          # 직전에 문제없던 SHA 찾기
sudo /opt/matfollow/deploy.sh <이전 SHA>
```

판단 기준과 확인 절차는 [되돌리기 안내서](../runbooks/rollback.md)에 있다.

### 8.2 DB 되돌리기

- 마이그레이션은 추가형만 하므로 앱을 되돌려도 DB는 그대로 둔다(7.2절).
- 스키마를 되돌려야 하면 새 마이그레이션으로 한다. 데이터를 되살려야 하면 [DB 복구 안내서](../runbooks/restore-database.md)를 쓴다.

### 8.3 인프라 되돌리기

Terraform으로 바꾼 설정(CloudFront, 보안 그룹, 서버 사양 등)은 그 PR을 되돌리는 PR을 합쳐 되돌린다. 콘솔에서 손으로 고치지 않는다.

## 9. 처음 한 번 하는 일(구축 순서) [계획 M6]

관리자 입력 도구(개발 3단계)가 나온 뒤에 한다. 사용자 작업(계정·결제·도메인)과 개발자 작업을 나눈다. 끝나면 이 문서의 상태 표시를 [구축됨]으로 바꾼다.

1. **사용자**: AWS 계정 만들기(사업자 정보), 루트 MFA, IAM Identity Center 관리자 사용자, AWS Budgets 예산 알림(월 50달러 기준 50·90·100%).
2. **사용자**: 도메인 `matfollow.com`·`matfollow.kr` 등록(국내 등록처, 자동 갱신·이전 잠금), 네임서버를 Route 53으로.
3. Terraform 상태 버킷(`matfollow-tfstate`)과 `matfollow-terraform` OIDC 역할을 손으로 한 번 만든다. 이후 모든 자원은 Terraform으로 만든다.
4. VPC·공개 서브넷·보안 그룹, ECR, S3 버킷(수명 주기·Object Lock), CloudTrail.
5. Parameter Store 비밀 이름 만들기, 값은 손으로 넣기(DB 비밀번호, 카카오·Google OAuth, 원본 확인 헤더).
6. EC2 서버(사용자 데이터로 Docker·Compose·CloudWatch 에이전트 설치), 탄력적 IP, `origin` 레코드, Data Lifecycle Manager 스냅숏 정책, 자동 복구 알림.
7. IAM 역할(4.3절), GitHub OIDC 공급자, 저장소 변수.
8. 첫 배포: 이미지 → `deploy.sh`(DB 첫 실행과 역할 → 마이그레이션 → 컨테이너) → 서버 안 연기 시험.
9. ACM 인증서(`us-east-1`), CloudFront(원본·캐시·원본 요청 정책, 원본 확인 헤더, apex 넘기기 함수), Route 53 레코드.
10. 첫 소유자 만들기(운영 매뉴얼 10.4절), `db-dump` 타이머.
11. 가용성 검사와 알림([운영 매뉴얼 4장](operations-manual.md)).
12. **확인**: 되돌리기를 한 번 실제로 하고([되돌리기 안내서](../runbooks/rollback.md)), 스냅숏과 덤프로 각각 복원을 한 번 해 본다([DB 복구 안내서](../runbooks/restore-database.md)). M6 완료 기준이다.

## 부록 A. 공식 문서

| 주제 | 문서 |
| --- | --- |
| Compose 네트워크 공간 공유 | [Compose file reference: network_mode](https://docs.docker.com/reference/compose-file/services/#network_mode) |
| Docker 로그를 CloudWatch로 | [Amazon CloudWatch Logs logging driver](https://docs.docker.com/engine/logging/drivers/awslogs/) |
| CloudFront 원본용 IP 목록 | [CloudFront managed prefix list](https://docs.aws.amazon.com/vpc/latest/userguide/working-with-aws-managed-prefix-lists.html) |
| CloudFront 원본 사용자 지정 헤더 | [Add custom headers to origin requests](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/add-origin-custom-headers.html) |
| CloudFront 요청 헤더(클라이언트 IP) | [Add CloudFront request headers](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/adding-cloudfront-headers.html) |
| CloudFront 요금제 | [CloudFront flat-rate pricing plans](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/flat-rate-pricing-plan.html) |
| SSM 원격 명령·접속·비밀 값 | [Run Command](https://docs.aws.amazon.com/systems-manager/latest/userguide/run-command.html), [Session Manager](https://docs.aws.amazon.com/systems-manager/latest/userguide/session-manager.html), [Parameter Store](https://docs.aws.amazon.com/systems-manager/latest/userguide/systems-manager-parameter-store.html) |
| EBS 스냅숏 자동화 | [Amazon Data Lifecycle Manager](https://docs.aws.amazon.com/ebs/latest/userguide/snapshot-lifecycle.html) |
| EC2 자동 복구 | [Automatic instance recovery](https://docs.aws.amazon.com/AWSEC2/latest/UserGuide/ec2-instance-recover.html) |
| SES 도메인 인증 | [Creating and verifying identities](https://docs.aws.amazon.com/ses/latest/dg/creating-identities.html) |
| GitHub Actions 인증 | [Configuring OpenID Connect in AWS](https://docs.github.com/actions/deployment/security-hardening-your-deployments/configuring-openid-connect-in-amazon-web-services) |
| 메일 발신자 기준 | [Gmail sender guidelines](https://support.google.com/mail/answer/81126) |

키운 뒤의 ECS·RDS 공식 문서는 [0005](../decisions/0005-hosting-on-aws.md)에 있다.

## 부록 B. 문서화하면서 찾은 빈틈과 제안

코드·인프라 변경은 이 문서에서 하지 않고, M6(또는 해당 마일스톤)에서 정해 결정 기록으로 남긴다.

| 번호 | 빈틈 | 제안 | 정할 때 |
| --- | --- | --- | --- |
| B3 | 운영 API가 시작할 때 Flyway를 돌리면 안 된다 | **처리함.** `prod` 프로필에 `spring.flyway.enabled: false`([0017](../decisions/0017-admin-ids-uptime-target-and-deploy-migrations.md)). 실행 방식은 7.1절 b단계 | M6 |
| B4 | `prod` 프로필이 API를 `127.0.0.1`에만 연다 | `web`이 `api`의 네트워크 공간을 함께 써서 닿는다. Compose 상태 검사는 컨테이너 안에서 돈다(4.2절) | M6 |
| B6 | DB가 서버 밖에 열려 있지 않아 개발자 PC에서 바로 닿지 않는다 | Session Manager로 서버에 들어가 `docker compose exec db psql`을 쓰거나 포트 포워딩한다. 세션 기록이 CloudWatch Logs와 Object Lock 버킷에 남는다 | M6 |
| B7 | 권한 변경 기록 3년, 접속기록 2년 보관 요구 | CloudTrail과 Session Manager 세션 기록을 Object Lock 버킷에 보낸다(4.5절). `postgis/postgis` 이미지에는 pgAudit이 없어 DB 안의 쿼리 감사는 세션 기록으로 대신한다. 부족하면 키운 뒤 RDS의 pgAudit을 쓴다 | M6 |
| B8 | 서버 한 대라 DB 시점 복구가 없다 | RPO 24시간(매일 덤프 + 스냅숏)으로 받아들인다. 정식 오픈 전에 RDS로 옮길지 0005의 조건으로 판단한다 | 정식 오픈 전 |
| B9 | 외부 가용성 검사 주소 | **처리함.** `https://www.matfollow.com/api/v1/site-settings`(본문에 `"maintenance"` 포함 확인, [0017](../decisions/0017-admin-ids-uptime-target-and-deploy-migrations.md)). 검사는 Route 53 상태 검사로 M6에서 만든다 | M6 |
| B10 | `mail-dispatch` 실행 간격 | 5분 간격으로 시작하고 지연을 보고 조정 | 메일을 만드는 PR |
| B11 | Dependabot에 Terraform 공급자 갱신이 없다 | Terraform을 더하는 PR에서 `terraform` 생태계를 함께 더한다 | M6 |
| B14 | 원본 TLS 인증서를 받는 방법 | Let's Encrypt DNS 검증(Route 53). 쓸 프록시와 플러그인은 M6에서 정한다 | M6 |


## 부록 C. 변경 이력

| 버전 | 날짜 | 내용 | 작성 |
| --- | --- | --- | --- |
| 1.0 | 2026-12-11 | 공개 저장소 기준 최종본 | Claude(요청: Jiyoon) |
