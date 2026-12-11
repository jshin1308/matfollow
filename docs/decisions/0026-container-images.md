---
status: accepted
date: 2026-12-11
---

# 웹·API 컨테이너 이미지: 저장소 안의 Dockerfile, 다단계 빌드, AOT 캐시, Compose 연기 시험

## 맥락과 문제

운영은 ECS Fargate 작업 하나에 `web`·`api` 두 컨테이너를 둔다([0025](0025-hosting-on-aws.md)). 앞으로 쓸 로컬 Kubernetes(kind)와 Jenkins도 같은 이미지를 쓴다. 그런데 저장소에는 이미지 빌드 정의가 없었다. 정할 것은 이미지를 무엇으로 만들지, 기반 이미지와 실행 사용자, API 시작 시간 대책, 그리고 이미지가 실제로 도는지 무엇으로 확인할지다.

## 고려한 선택지

- 저장소의 Dockerfile(다단계 빌드)
- Spring Boot Buildpacks(`spring-boot:build-image`)와 Nuxt용 Dockerfile
- 미리 만든 jar를 복사하는 Dockerfile(Spring 문서의 기본 예)

## 결정

고른 것: "저장소의 Dockerfile(다단계 빌드)". 이유:

- 웹과 API를 같은 방식(`docker build`)으로 만들고, 로컬·CI·Jenkins·kind가 같은 명령을 쓴다. Buildpacks는 API에만 쓸 수 있어 두 방식을 함께 관리해야 한다.
- 빌드 단계까지 이미지 안에서 해서 `docker compose --profile app up --build` 하나로 전체 스택이 뜬다. 미리 만든 jar를 복사하는 방식은 Maven을 먼저 돌려야 하고, jar와 소스가 어긋날 수 있다.

| 항목 | `api/Dockerfile` (맥락: 저장소 루트) | `web/Dockerfile` (맥락: `web/`) |
| --- | --- | --- |
| 빌드 단계 | `eclipse-temurin:25-jdk-noble`, Maven Wrapper로 `-pl api -am package`. 형식 검사·시험은 CI `api` 작업이 하므로 건너뜀 | `node:24-trixie-slim`, `npm ci --ignore-scripts` → `nuxt prepare` → `nuxt build` |
| 실행 단계 | `eclipse-temurin:25-jre-noble`, [Spring 공식 Dockerfile 문서](https://docs.spring.io/spring-boot/reference/packaging/container-images/dockerfiles.html)의 계층 추출(`-Djarmode=tools extract --layers`) | 같은 Node 이미지에 `.output/`만 담음([Nuxt Node 서버 배포](https://nuxt.com/docs/getting-started/deployment#nodejs-server)) |
| 시작 시간 | [AOT 캐시](https://docs.spring.io/spring-boot/reference/packaging/aot-cache.html)(Java 25): 빌드 중 연습 실행으로 `app.aot`를 만들고 `-XX:AOTCache`로 실행 | 해당 없음 |
| 사용자 | UID 10001(`matfollow`) | UID 1000(`node`) |
| 포트 | 8081(프로필이 `127.0.0.1` 바인딩을 정함) | 8080(`PORT`), `0.0.0.0` |
| 메모리 | `-XX:MaxRAMPercentage=75`(작업 메모리 한도 기준) | Node 기본값 |

- 기반 이미지는 `태그@sha256:digest`로 고정하고 Dependabot `docker` 생태계가 올린다. 외부 액션을 커밋 SHA로 고정하는 규칙([0007](0007-code-format-and-ci-gates.md))과 같은 이유다. 모두 `linux/amd64`·`linux/arm64` 다중 아키텍처 이미지라 Graviton(0025)에서 그대로 빌드된다.
- 실행 사용자를 숫자로 적는다. Kubernetes `runAsNonRoot`는 이름으로 된 사용자를 확인하지 못한다.
- Maven Wrapper는 `unzip`이 없으면 `.tar.gz`를 받아 `.zip`용 체크섬 확인에 실패한다. 빌드 단계에 `unzip`을 설치한다.
- AOT 연습 실행은 앱 문맥이 뜨면 바로 끝나 DB에 붙지 않는다. 필수 설정(DB 주소, 소셜 로그인 키)은 그 `RUN` 줄에만 자리 값으로 넣고 이미지 환경 변수로 남기지 않는다. 로컬에서 API 시작이 약 4.0초에서 2.7초로 줄었다.
- `compose.yaml`에 `app` 프로필로 `api`·`web`을 더한다. 평소 `docker compose up -d`는 지금처럼 DB만 띄운다.
- 확인은 `infra/docker/smoke-test.sh` 하나로 한다. 이미지를 빌드해 띄우고 ① 웹 첫 화면 200 ② 웹을 거친 `/api/v1/site-settings`(웹 → Nitro 프록시 → API → DB) ③ 두 컨테이너가 root가 아님을 본다. CI의 `컨테이너 이미지` 작업이 같은 스크립트를 돌리고 `CI 통과`에 묶인다.

이 결정에 넣지 않은 것: 레지스트리(ECR) 올리기, 태그 규칙, SBOM, ECS 작업 정의는 M6 배포 작업에서 0025에 맞춰 정한다.

### 결과

- 좋은 점: 로컬·CI·kind·Jenkins·ECS가 같은 이미지를 쓴다. 이미지가 깨지는 PR은 CI가 막는다. 앱 코드만 바뀌면 마지막 계층만 다시 받는다.
- 나쁜 점: CI에서 API를 한 번 더 빌드해 시간이 몇 분 늘어난다. AOT 캐시 때문에 API 이미지가 약 20MB(압축) 커진다. AOT 캐시는 같은 JVM과 같은 jar에서만 효과가 있어, 기반 이미지를 바꾸면 이미지를 다시 빌드해야 한다(Dockerfile이 늘 함께 만든다).

### 확인 방법

- CI `컨테이너 이미지` 작업(`infra/docker/smoke-test.sh`).
- M6 첫 배포에서 ARM64 이미지로 ECS 작업이 뜨는지 본다.
