---
status: accepted(오픈 전 배포 방식은 0027로 대체, 키운 뒤의 목표 구성)
date: 2026-12-10
---

# AWS 서울 리전의 ECS Fargate 작업 하나(Nuxt + Spring)로 배포한다

> 오픈 전 배포는 [0027](0027-single-ec2-before-launch.md)(EC2 한 대 + Docker Compose)로 한다. 이 기록의 ECS Fargate + ALB + RDS 구성은 0027의 "키우는 조건"이 오면 옮겨 갈 목표 구성이다. 클라우드(AWS 서울), CloudFront 앞단, 클라이언트 IP, 로그 형식은 두 기록이 같다. 아래의 "쿠버네티스 학습은 로컬 kind에서 한다"는 0027에서 하지 않기로 했다.

[0005](0005-hosting-on-google-cloud.md)(Google Cloud Cloud Run)를 대체한다. 앱 구조와 DB 스키마는 바꾸지 않는다.

## 맥락과 문제

맛팔로우는 포트폴리오 목적도 있다. 국내 대기업·중견기업 백엔드 공고 35건(2026년 10~12월)을 읽어 보니 클라우드를 적은 13건 거의 모두가 AWS였고 GCP는 2건이었다. 배포(M6)는 아직 짓지 않았으므로 지금 바꾸면 비용이 문서와 설정 몇 곳으로 끝난다. 0005가 지키려던 것(웹과 API를 한 묶음으로 배포·되돌리기, localhost 통신, 직접 관리할 서버 없음, 같은 리전의 관리형 PostgreSQL + PostGIS)은 그대로 지켜야 한다.

## 고려한 선택지

- ECS Fargate 서비스(작업 하나에 `web`·`api` 컨테이너) + ALB + CloudFront, 인프라는 Terraform
- ECS Express Mode(이미지와 역할만 주면 Fargate·ALB·자동 확장을 한 번에 만듦)
- App Runner
- EKS(쿠버네티스)
- Google Cloud 유지(0005)

## 결정

고른 것: "ECS Fargate 서비스 + ALB + CloudFront, 인프라는 Terraform". 이유:

- 같은 작업 안의 컨테이너는 네트워크 공간을 함께 써서 `localhost`로 통신한다([ECS awsvpc 네트워크](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/task-networking-awsvpc.html)). 0005의 "Nuxt가 `127.0.0.1:8081`로 Spring을 부른다"는 구조와 한 묶음 배포·되돌리기를 그대로 옮길 수 있다.
- App Runner는 신규 고객을 받지 않는다([AWS 공지](https://docs.aws.amazon.com/apprunner/latest/dg/apprunner-availability-change.html)).
- Express Mode는 자원을 AWS가 대신 만들어 Terraform 코드와 실제 자원이 어긋나기 쉽다. 같은 자원(Fargate 서비스, ALB, 자동 확장)을 Terraform으로 직접 적는다.
- EKS는 클러스터 관리비만 시간당 0.10달러(월 약 73달러)이고 업그레이드를 직접 챙겨야 한다. 쿠버네티스 학습은 로컬 kind에서 한다(Jenkins·Docker·K8s 계획).
- RDS for PostgreSQL 18이 PostGIS 3.6.3, pg_trgm 1.6, pg_cron 1.6.7을 지원해 마이그레이션과 세션 정리를 그대로 쓴다([RDS 확장 버전](https://docs.aws.amazon.com/AmazonRDS/latest/PostgreSQLReleaseNotes/postgresql-extensions.html)).

### 구성 대응

| 0005 (Google Cloud) | 이 결정 (AWS `ap-northeast-2`) |
| --- | --- |
| Cloud Run 서비스 `matfollow`(받는 컨테이너 `web` 8080 + 사이드카 `api` 127.0.0.1:8081), 최소 1·최대 4대 | ECS Fargate 서비스 `matfollow`, 작업 정의에 같은 두 컨테이너, ARM64(Graviton), 최소 1·최대 4작업 |
| Cloud Run Job(`migrate`, `mail-dispatch`, `db-dump`, 관리 명령) | 같은 이미지의 일회성 ECS 작업. 정기 실행은 EventBridge Scheduler |
| Cloud SQL Enterprise `db-g1-small`, 사설 IP, IAM DB 인증 | RDS `db.t4g.small`(2 vCPU·2GiB), 사설 서브넷, 공개 접근 끔. DB 비밀번호는 Secrets Manager(IAM DB 인증은 JDBC 래퍼 의존성이 늘어 쓰지 않음) |
| Firebase Hosting(CDN, 인증서) | CloudFront(ACM 인증서) → 내부 ALB. CloudFront VPC 원본으로 사설 서브넷의 ALB에 붙어 ALB가 인터넷에 열리지 않는다([VPC 원본](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/private-content-vpc-origins.html)) |
| Direct VPC egress | VPC 하나, 가용 영역 2개. 공개 서브넷: Fargate 작업(밖으로 나가는 호출용 공인 IP, 보안 그룹은 ALB에서만 받음). 사설 서브넷: 내부 ALB, RDS. NAT 게이트웨이는 두지 않는다 |
| Secret Manager | Secrets Manager(작업 정의의 `secrets`로 주입) |
| Artifact Registry | ECR(이미지 `web`, `api`, `jobs`, 올릴 때 취약점 검사) |
| Cloud Storage(덤프·감사 로그·타일) | S3(수명 주기 규칙은 0018과 배포 가이드 그대로) |
| Cloud Logging·Monitoring·Trace | CloudWatch Logs·지표·알림. 추적은 OpenTelemetry로 내보내고 받는 곳은 M6에서 정한다 |
| GitHub Actions → Google Cloud(워크로드 아이덴티티) | GitHub Actions → AWS(OIDC로 IAM 역할을 받아 장기 키 없음) |
| PR마다 태그 배포(트래픽 0%) | 미리보기 서비스 하나(평소 0작업, 확인할 때 1작업), ALB 호스트 규칙, 같은 RDS의 `matfollow_preview` DB |

### 바뀌는 코드와 설정 (별도 PR, 반영함)

- 클라이언트 IP: Firebase의 `X-Fah-Client-Ip` 대신 CloudFront가 붙이는 `CloudFront-Viewer-Address`를 읽는다([CloudFront 요청 헤더](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/adding-cloudfront-headers.html)). 원본 요청 정책에 이 헤더를 넣는다. 규칙은 0013대로 `ClientIpResolver` 한 곳에 둔다.
- 로그: Cloud Logging 전용 형식(`CloudLoggingJsonFormatter`, 0011) 대신 Spring Boot 내장 구조화 로그 형식을 쓴다. 우리 코드로 형식을 유지할 이유가 없어진다.
- 설정: `matfollow.observability.gcp-project-id`와 `GOOGLE_CLOUD_PROJECT`를 뺀다.
- 반영: `matfollow.client-ip.source`는 `remote-address`·`cloudfront` 둘만 받는다(IPv6는 대괄호가 있든 없든 마지막 콜론 앞을 IP로 읽고, 포트가 없거나 숫자가 아니면 읽지 않음). 배포 프로필은 `logging.structured.format.console: ecs`와 `logging.structured.ecs.service.environment`(프로필 이름)를 쓴다. ECS 형식은 MDC의 `traceId`·`spanId`를 필드로 넣는다([Spring Boot 구조화 로그](https://docs.spring.io/spring-boot/reference/features/logging.html#features.logging.structured)).
- 세션 쿠키 이름 `__session`은 Firebase 때문에 정했지만 CloudFront에도 문제가 없어 그대로 둔다(0004·0019).

### 비용 (부가세 별도, 서울 리전 온디맨드 가격, 2026-12-10)

가격은 [AWS Price List API](https://pricing.us-east-1.amazonaws.com/offers/v1.0/aws/index.json)의 `ap-northeast-2` 값이고, 한 달은 730시간으로 계산했다.

| 항목 | 단가 | 최소 비용안 | 필요 비용안 |
| --- | --- | --- | --- |
| Fargate ARM 작업 1개 상시 | vCPU 0.03725달러/시간, GB 0.00409달러/시간 | 0.5 vCPU·2GB: 19.6달러 | 1 vCPU·2GB: 33.2달러 |
| ALB | 0.0225달러/시간 + LCU 0.008달러/시간 | 약 22달러 | 약 22달러 |
| RDS PostgreSQL 단일 AZ + gp3 20GB | t4g.micro 0.025, t4g.small 0.051, m7g.large 0.2344달러/시간, 저장 0.131달러/GB-월 | t4g.small: 39.8달러 | m7g.large(2 vCPU·8GiB): 173.7달러 |
| 공인 IPv4(작업 1개) | 0.005달러/시간 | 3.7달러 | 3.7달러 |
| CloudWatch(로그 2GB, 알림 10개) | 수집 0.76달러/GB, 알림 0.10달러 | 약 2.5달러 | 약 5달러 |
| Secrets Manager 5개 | 0.40달러/개 | 2달러 | 2달러 |
| CloudFront, ECR, S3, Route 53, EventBridge, 정기 작업 | CloudFront 무료 구간 안 | 약 3달러 | 약 5달러 |
| **합계** | | **약 93달러** | **약 245달러** |

- 0005의 최소 비용안(65~93달러)의 위쪽 끝과 비슷하다. Cloud Run과 달리 부하 분산기가 처음부터 필요하고 작업이 0대까지 줄지 않기 때문이다. 대신 0005 필요 비용안에 있던 "부하 분산기로 바꾸기"가 처음부터 들어 있다.
- 필요 비용안의 RDS는 0005의 "전용 1 vCPU·3.75GiB"에 가장 가까운 비버스트형 최소 사양(`db.m7g.large`)으로 잡았다. 버스트형 `db.t4g.medium`(2 vCPU·4GiB, 77.1달러)으로 충분하면 합계가 약 150달러로 0005 필요 비용안(136~161달러)과 비슷해진다. 다중 AZ로 바꾸면 RDS 값이 두 배가 된다. 오픈 전 부하 시험 결과로 정한다.
- 더 줄이려면 RDS를 `db.t4g.micro`(1GiB, 20.9달러)로 내릴 수 있지만, PostGIS와 세션 표를 함께 쓰기에 메모리가 빠듯해 권하지 않는다.
- 비용 경보: AWS Budgets로 예산의 50%·90%·100%에서 알린다(운영 매뉴얼의 기존 기준).

### 결과

- 좋은 점: 채용 공고에서 가장 많이 요구하는 클라우드를 직접 운영해 본 기록이 남는다. ALB·Terraform·OIDC 배포가 처음부터 들어간다. 앱 코드는 세 곳(클라이언트 IP, 로그 형식, 설정)만 바뀐다.
- 나쁜 점: 최소 비용이 0005 견적의 아래쪽보다 월 약 30달러 높다. Cloud Run처럼 PR마다 공짜에 가까운 미리보기를 만들 수 없어 미리보기를 하나로 줄인다. VPC·보안 그룹·ALB를 우리가 Terraform으로 직접 관리한다.
- 0005가 Cloud Run의 "요청 밖에서는 CPU가 없다"는 제약 때문에 정한 설계(세션 정리를 pg_cron으로, 정기 작업은 별도 작업으로)는 Fargate에서도 맞는 설계라 그대로 둔다.

### 확인 방법

- M6에서 Terraform으로 운영·미리보기를 만들고, 배포 → 되돌리기(이전 작업 정의 개정)를 한 번 해 본다.
- 첫 배포 뒤 한 달 실제 청구액을 이 표와 비교해 운영 매뉴얼의 비용 절을 고친다.
- 클라이언트 IP는 CloudFront를 거친 실제 요청으로 확인한다(0013의 "M6에서 실제 요청으로 확인"을 이어받음).
