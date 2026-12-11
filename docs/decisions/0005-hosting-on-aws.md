---
status: accepted
date: 2026-12-11
---

# AWS 서울 리전에 배포한다: 오픈 전에는 EC2 한 대 + Docker Compose, 키운 뒤에는 ECS Fargate + RDS

## 맥락과 문제

2026-12-11 기준으로 운영자 로그인·권한·초대(M1~M4)는 끝났지만, 사용자가 볼 화면(지도, 가게·영상 페이지)과 운영자가 콘텐츠를 넣을 입력 도구는 아직 없다. 처음부터 ECS Fargate + ALB + RDS로 가면 오픈 전부터 월 약 100달러가 들고, VPC·ALB·ECS 블루/그린·RDS를 Terraform으로 만드는 데 2주가량이 든다.

기획서가 꼽은 가장 큰 위험은 콘텐츠 공급과 수요 검증이다(서비스 기획서 14장). 비용과 시간은 그 위험을 줄이는 데 먼저 쓴다. 맛팔로우는 포트폴리오 목적도 있어서, 국내 백엔드 공고가 가장 많이 요구하는 클라우드를 직접 운영한 기록이 남아야 한다.

## 고려한 선택지

- EC2 한 대(`t4g.medium`)에 웹·API·DB를 Docker Compose로, 앞단은 CloudFront
- Lightsail 4GB 인스턴스 한 대(월 24달러, 디스크·IPv4·전송 포함)
- 처음부터 ECS Fargate + ALB + RDS(월 약 100달러)
- Oracle Cloud 무료 서버, 무료 DB 서비스, Lambda로 다시 쓰기
- Google Cloud(Cloud Run + Cloud SQL + Firebase Hosting)
- Hetzner 서버 한 대

## 결정

고른 것: "EC2 한 대 + Docker Compose + CloudFront". 이유:

- 월 고정비가 약 39달러로 ECS·RDS 최소 구성(약 100달러)의 40% 수준이다. 입력 도구가 나오기 전에는 로컬 Compose만 쓰므로 0달러다.
- 로컬 `compose.yaml`과 저장소의 컨테이너 이미지([0025](0025-container-images.md))를 거의 그대로 운영에 쓴다. 새로 배울 자원이 적어 배포를 3~5일에 붙인다.
- EC2·S3·CloudFront·IAM OIDC·SSM·Terraform 경험은 그대로 남는다. 국내 공고에서 많이 요구하는 키워드다. Lightsail은 월 15달러 싸지만 공고에 나오는 이름이 아니다.
- 지표가 요구할 때 RDS·ECS로 옮기는 과정이 그 자체로 설계 판단의 기록이 된다.
- 버린 안: Oracle 무료 서버는 2026-06-15에 공지 없이 무료 한도를 절반(2 OCPU·12GB)으로 줄였고 놀고 있는 서버를 회수할 수 있다([Oracle 무료 자원](https://docs.oracle.com/en-us/iaas/Content/FreeTier/resourceref.htm)). 무료 DB 서비스는 서울 리전이 없고, Lambda는 Spring 코드를 크게 고쳐야 한다.

- 돈만 보면 Oracle 무료 서버 + Cloudflare, Cloud Run + 무료 DB, Hetzner가 월 0~7달러로 더 싸다. 그래도 소유자가 시장 점유율 1위인 AWS를 쓰기로 정했다(2026-12-11). 운영 서비스용이라고 약관에 적힌 것도 AWS 유료 플랜뿐이다([AWS 무료·유료 플랜](https://docs.aws.amazon.com/awsaccountbilling/latest/aboutv2/free-tier-plans.html)).
- 지출은 늦게 시작한다. 관리자 입력 도구가 나올 때까지 로컬 Compose만 쓰고, AWS 가입과 서버는 베타를 열 때 시작한다. 도메인 `matfollow.com`은 서버를 만들기 전에 산다.

### 구성

| 항목 | 정한 것 |
| --- | --- |
| 서버 | EC2 `t4g.medium`(2 vCPU·4GiB, Graviton), Amazon Linux 2023 ARM64, gp3 30GB, 공개 서브넷, 탄력적 IP 하나. 서버 상태 검사가 실패하면 EC2 자동 복구 |
| 컨테이너 | Docker Compose. `api`(Spring, `prod` 프로필), `web`(Nuxt), `db`(`postgis/postgis:18-3.6`, EBS 볼륨), `proxy`(TLS 종료, 443만 연다) |
| 웹 → API | `web`은 `network_mode: service:api`로 `api`와 네트워크 공간을 함께 쓴다. `http://127.0.0.1:8081`로 부르므로 `prod` 프로필의 `server.address: 127.0.0.1`과 `NUXT_API_BASE` 기본값을 바꾸지 않는다 |
| 앞단 | CloudFront → `origin.matfollow.com`(탄력적 IP) HTTPS. 보안 그룹은 AWS 관리형 접두사 목록 `com.amazonaws.global.cloudfront.origin-facing`에서 오는 443만 받는다. 다른 CloudFront 배포를 거친 요청을 막기 위해 원본 사용자 지정 헤더(비밀 값)를 `proxy`가 확인한다. 원본 요청 정책으로 쿠키 `__session`과 `CloudFront-Viewer-Address`를 넘긴다([CloudFront 요청 헤더](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/adding-cloudfront-headers.html)) |
| 원본 TLS | `proxy`가 Let's Encrypt 인증서를 DNS 검증(Route 53)으로 받는다. 보안 그룹이 CloudFront만 받아 HTTP 검증을 쓸 수 없기 때문이다. 쓸 프록시(Caddy 등)는 배포 PR에서 정한다 |
| 접속 | SSH 포트를 열지 않는다. 사람은 SSM Session Manager로만 들어가고, 세션 기록을 CloudWatch Logs에 남긴다 |
| 비밀 값 | SSM Parameter Store `SecureString`(표준, 무료)의 `/matfollow/prod/*`. 배포할 때 서버가 읽어 root만 읽는 `.env`로 만든다. Secrets Manager는 쓰지 않는다 |
| 배포 | GitHub Actions가 OIDC로 IAM 역할을 받아 ARM64 이미지를 ECR에 커밋 SHA로 올리고, `aws ssm send-command`로 서버에서 마이그레이션 → `docker compose up -d` → 연기 시험을 돌린다. 되돌리기는 이전 SHA로 같은 명령 |
| 마이그레이션 | 같은 `api` 이미지를 마이그레이션 역할(`matfollow_owner`)로 한 번 실행하고 끝낸다([0017](0017-admin-ids-uptime-target-and-deploy-migrations.md) 그대로) |
| 정기 작업 | 서버가 늘 켜져 있으므로 메일 발송 같은 앱 작업은 API 안의 예약 작업으로 돌린다(서버 한 대라 중복 실행이 없다). `db-dump`는 서버의 systemd 타이머가 돌린다. 별도 `jobs` 모듈은 두지 않는다 |
| 세션 정리 | Spring Session JDBC의 내장 정리 작업이 만료된 세션을 지운다([0019](0019-operator-login-and-session.md)) |
| 백업 | 매일 `pg_dump` → S3([0018](0018-backup-scope-includes-passkeys.md) 범위 그대로) + Data Lifecycle Manager로 매일 EBS 스냅숏 7개. 데이터 손실 목표(RPO)는 24시간, 복구 시간 목표(RTO)는 4시간 |
| 로그·감시 | Docker `awslogs` 드라이버로 CloudWatch Logs(`/matfollow/web`, `/matfollow/api`, `/matfollow/db`). EC2 기본 지표 + CloudWatch 에이전트(메모리·디스크). 외부 가용성 검사는 Route 53 상태 검사 |
| 메일 | Amazon SES. 서버의 IAM 역할로 보내 키가 없다. 메일 발송을 만드는 PR(개발 3·4단계)에서 붙인다 |
| 인프라 코드 | Terraform은 유지하되 작게: VPC 하나(공개 서브넷), EC2·보안 그룹·탄력적 IP, ECR, S3, CloudFront, Route 53, IAM(서버 역할, GitHub OIDC 역할) |
| 미리보기 | 두지 않는다. 확인은 로컬 `docker compose --profile app`으로 한다 |
| 로그 형식 | 배포 프로필은 Spring Boot 내장 ECS(Elastic Common Schema) JSON을 표준 출력에 쓴다([0011](0011-api-modules-and-operations-baseline.md)) |

### 키우는 조건

| 조건(하나라도) | 할 일 | 월 비용(서울, 부가세 별도) |
| --- | --- | --- |
| 하루치 데이터 손실을 받아들일 수 없음(정식 오픈, 매일 입력이 쌓임) 또는 메모리 80%가 계속됨 | DB를 RDS `db.t4g.small`로 옮긴다(`pg_dump`·`pg_restore`) | 약 80달러 |
| CPU 70%가 계속됨, p95가 목표의 2배, 또는 무중단 배포가 필요함 | 아래 "키운 뒤의 목표 구성"대로 ECS Fargate + ALB. 이때 정기 작업은 ShedLock 같은 잠금이나 별도 작업으로 옮긴다 | 약 100달러 이상 |
| 회원 기능(Phase 2) 공개 | 다중 AZ 검토 | 그때 산정 |

### 키운 뒤의 목표 구성

위 조건이 오면 같은 AWS 계정, 같은 컨테이너 이미지로 아래 구성으로 옮긴다. 앱 코드는 거의 바뀌지 않고 DB는 덤프·복원으로 옮긴다.

| 항목 | 정한 것 |
| --- | --- |
| 앱 | ECS Fargate 서비스 하나. 작업 정의에 `web`(8080)과 `api`(127.0.0.1:8081) 두 컨테이너를 두어 지금처럼 localhost로 통신하고 한 묶음으로 배포·되돌린다([ECS awsvpc 네트워크](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/task-networking-awsvpc.html)). ARM64, 최소 1·최대 4작업 |
| 앞단 | CloudFront → 내부 ALB. CloudFront VPC 원본으로 붙어 ALB가 인터넷에 열리지 않는다([VPC 원본](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/private-content-vpc-origins.html)) |
| DB | RDS for PostgreSQL 18 `db.t4g.small`, 사설 서브넷, 공개 접근 끔. PostGIS 3.6과 pg_trgm을 지원한다([RDS 확장 버전](https://docs.aws.amazon.com/AmazonRDS/latest/PostgreSQLReleaseNotes/postgresql-extensions.html)). 비밀번호는 Secrets Manager |
| 정기 작업 | 같은 이미지의 일회성 ECS 작업을 EventBridge Scheduler가 돌린다. API 안의 예약 작업은 여러 대에서 겹치지 않게 이때 옮긴다 |
| 비용 | 최소 약 93달러(Fargate 0.5 vCPU·2GB 19.6, ALB 약 22, RDS `db.t4g.small` 39.8, 그 밖 약 11달러). 회원 기능까지 가면 150~245달러 |

고르지 않은 것: App Runner는 신규 고객을 받지 않는다([AWS 공지](https://docs.aws.amazon.com/apprunner/latest/dg/apprunner-availability-change.html)). ECS Express Mode는 자원을 AWS가 대신 만들어 Terraform 코드와 어긋나기 쉽다. EKS는 클러스터 관리비만 월 약 73달러이고 업그레이드를 직접 챙겨야 한다.

### 하지 않는 것

- Jenkins와 쿠버네티스: GitHub Actions와 하는 일이 겹치고 운영에 쓰이지 않는다.
- 개발 순서: 배포(M6)보다 관리자 입력 도구(개발 3단계)를 먼저 만들고, 그다음 가벼운 배포, 공개 화면 최소판, 성시경 한 채널 약 50곳으로 링크 공유 베타 순서로 간다(서비스 기획서 12장).
- 문서: 새 기획·설계 문서는 더 만들지 않는다. 결정 기록은 실제로 고른 것이 있을 때만 쓰고, 기존 문서는 그 기능을 바꾸는 PR에서 그 부분만 고친다.

### 비용 (부가세 별도, 서울 리전 온디맨드, 2026-12-01 가격)

가격은 [AWS Price List API](https://pricing.us-east-1.amazonaws.com/offers/v1.0/aws/AmazonEC2/current/ap-northeast-2/index.csv)의 `ap-northeast-2` 값이고, 한 달은 730시간이다.

| 항목 | 단가 | 월 |
| --- | --- | --- |
| EC2 `t4g.medium` | 0.0416달러/시간 | 30.4달러 |
| EBS gp3 30GB | 0.0912달러/GB-월 | 2.7달러 |
| 공인 IPv4 1개 | 0.005달러/시간 | 3.7달러 |
| EBS 스냅숏, S3 덤프, Route 53 호스팅 영역·상태 검사, CloudWatch | 스냅숏 0.05달러/GB-월 등 | 약 2~3달러 |
| CloudFront, SSM Parameter Store 표준, ECR | 이 규모에서는 무료 구간 안 | 0달러 |
| **합계** | | **약 39~40달러** |

- 새 AWS 계정은 최대 200달러 크레딧을 6개월 안에 쓸 수 있다([AWS 공지](https://aws.amazon.com/about-aws/whats-new/2025/07/aws-free-tier-credits-month-free-plan)). 시계가 가입 날부터 돌기 때문에 서버가 필요한 날(입력 도구가 나올 때) 가입한다.
- CloudFront 무료 요금제(월 요청 100만, 전송 100GB, WAF 규칙 5개)는 무료 플랜 계정이 쓸 수 없다([CloudFront 요금제](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/flat-rate-pricing-plan.html)). 그동안은 종량제로 쓰고, 유료 플랜으로 바꾼 뒤 무료 요금제를 검토한다. 무료 요금제는 사용자 지정 원본 요청 정책을 막으므로, `CloudFront-Viewer-Address`를 넘기는 관리형 정책으로 되는지 그때 확인한다.
- `t4g.small`(2GiB, 0.0208달러/시간)로 내리면 약 23달러지만 Spring·Nuxt·PostGIS를 2GiB에 넣기는 빠듯해 쓰지 않는다.

### 결과

- 좋은 점: 오픈 전 비용이 월 약 60달러 줄고, ECS·Terraform 네트워크 작업(약 2주)을 뒤로 미뤄 사용자 화면이 빨라진다. 로컬과 운영이 같은 Compose 파일이라 확인이 쉽다.
- 나쁜 점: 서버 한 대가 멈추면 사이트 전체가 멈춘다(자동 복구로 몇 분). 배포 중 30초가량 끊길 수 있다. RDS와 달리 시점 복구가 없어 최악의 경우 하루치 입력을 잃는다. DB 패치·업그레이드를 우리가 한다. 정기 작업이 API 안에 있어 서버를 늘릴 때 옮겨야 한다.

### 확인 방법

- 배포 PR에서 Terraform으로 서버를 만들고, 배포 → 이전 SHA로 되돌리기를 한 번 해 본다.
- EBS 스냅숏과 `pg_dump` 파일로 각각 한 번 복원해 본다(운영 매뉴얼 7.3절).
- `CloudFront-Viewer-Address`가 Nuxt를 거쳐 Spring까지 실제 사용자 IP로 오는지 실제 요청으로 확인한다(백로그 IDEA-025).
- 첫 한 달 청구액을 위 표와 비교한다(백로그 IDEA-030).

### 바뀐 것

이 기록은 호스팅을 두 번 고친 끝의 최종본이다. 앞의 두 안은 배포하기 전에 바꿔서 옮길 데이터나 자원이 없었다.

- 처음(2026-12-10)에는 Google Cloud(Cloud Run 한 서비스 + Cloud SQL + Firebase Hosting)를 골랐다. 웹과 API를 한 묶음으로 배포하고 localhost로 통신한다는 구조는 이때 정했고 지금도 같다.
- 국내 백엔드 공고 35건(2026년 10~12월) 가운데 클라우드를 적은 13건이 거의 모두 AWS였고 GCP는 2건이어서 AWS(ECS Fargate + ALB + RDS)로 바꿨다. 이때 클라이언트 IP를 `CloudFront-Viewer-Address`에서 읽고, 로그를 Spring Boot 내장 형식으로 쓰도록 코드를 고쳤다.
- 오픈 전에는 그 구성이 비용과 시간에 비해 과해서 EC2 한 대로 줄이고, ECS·RDS는 키운 뒤의 목표로 남겼다.
