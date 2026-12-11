---
status: superseded by 0025
date: 2026-12-10
---

# Google Cloud 서울의 Cloud Run 한 서비스로 배포한다

> [0025](0025-hosting-on-aws.md)로 대체됐다. 운영 환경은 AWS 서울 리전의 ECS Fargate다.

## 맥락과 문제

직접 운영할 서버 없이, 관리할 플랫폼을 최소로 두고(Google Cloud·GitHub·Mailgun), 웹·API·DB를 같은 리전·네트워크에 두어야 한다.

## 고려한 선택지

- Cloud Run 한 서비스(받는 컨테이너 Nuxt + Spring 사이드카) + Firebase Hosting
- 웹은 Vercel, API는 Cloud Run
- 웹·API를 각각 별도 Cloud Run 서비스로

## 결정

고른 것: "Cloud Run 한 서비스 + Firebase Hosting". 이유: 웹과 API가 같은 인스턴스에서 localhost로 통신해 네트워크 홉과 CORS가 없고, 한 리비전으로 함께 배포·롤백된다.

- Spring은 `127.0.0.1:8081`에서만 받고, 브라우저는 같은 출처의 `/api`로 부른다.
- Cloud SQL은 사설 IP와 Direct VPC egress, IAM DB 인증으로 붙는다.
- 최소 1대 상시, 최대 4대 × Hikari 풀 5로 시작한다.

### 결과

- 좋은 점: 무중단 배포와 이전 리비전으로 즉시 롤백. 필요 비용안(부하 분산기 + Cloud CDN + Cloud Armor)으로 코드 변경 없이 바꿀 수 있다.
- 나쁜 점: Spring 사이드카의 시작 시간이 배포·확장 속도를 좌우한다(M6에서 AOT 캐시로 대응).

### 확인 방법

- M6에서 실제 배포와 되돌리기를 한 번 해 본다.
