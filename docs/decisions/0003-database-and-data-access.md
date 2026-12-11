---
status: accepted
date: 2026-12-10
---

# DB와 데이터 접근

> DB를 어디에 두는지(Cloud SQL)는 [0025](0025-hosting-on-aws.md)로 대체됐다. RDS for PostgreSQL 18 + PostGIS 3.6을 쓰고, 나머지(Flyway, MyBatis, 스키마 규칙)는 그대로다.

## 맥락과 문제

가게 좌표·영역 조회·이름 검색이 핵심이고, 비용과 관리 부담이 작아야 하며, API와 같은 클라우드·네트워크에 있어야 한다.

## 고려한 선택지

- Cloud SQL for PostgreSQL 18 + PostGIS 3.6(서울, 사설 IP)
- Supabase(PostgreSQL)
- Oracle

## 결정

고른 것: "Cloud SQL for PostgreSQL 18 + PostGIS 3.6". 이유: 지도 도구가 표준으로 지원하는 PostGIS와 pg_trgm을 쓰고, 백업·패치·시점 복구를 관리형으로 맡기면서도 일반 PostgreSQL이라 옮길 수 있다. 18은 Cloud SQL 기본 버전이자 최신 안정판이다(2026-12-10 확인).

함께 정한 규칙:

- 앱 표는 모두 `app` 스키마에 둔다(`public` 스키마는 쓰지 않는다).
- 스키마의 유일한 원본은 Flyway SQL 파일(`api/src/main/resources/db/migration/V<yyyyMMddHHmm>__<설명>.sql`)이다. 앞으로만 가고, 적용한 파일은 고치지 않는다.
- DB 접근은 MyBatis(SQL 직접 작성). 값은 `#{}`로만 넣고 `${}`는 쓰지 않는다. 결과는 Java record로 받는다.
- 모든 제약·트리거·매퍼 쿼리는 운영과 같은 `postgis/postgis:18-3.6` 이미지(Testcontainers)에서 시험한다.

### 결과

- 좋은 점: 제약·PostGIS를 그대로 쓰고 실행 계획을 직접 본다.
- 나쁜 점: SQL을 직접 쓰므로 매퍼마다 DB 시험이 필요하다.

### 확인 방법

- `MatfollowApiApplicationTests`가 시험 DB가 PostgreSQL 18이고 PostGIS 3.6을 쓸 수 있는지, MyBatis가 Spring Boot 4.2에서 붙는지 확인한다(M1).
- M2에서 마이그레이션 전체와 ERD 스모크 시험을 Testcontainers로 옮긴다.
