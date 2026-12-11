---
status: accepted
date: 2026-12-10
---

# DB와 데이터 접근

## 맥락과 문제

가게 좌표·영역 조회·이름 검색이 핵심이고, 비용과 관리 부담이 작아야 하며, API와 같은 네트워크에 있어야 한다.

## 고려한 선택지

- PostgreSQL 18 + PostGIS 3.6
- PostgreSQL 호환 서비스형 DB(인증·API가 함께 묶인 것)
- Oracle Database

## 결정

고른 것: "PostgreSQL 18 + PostGIS 3.6". 이유: 지도 도구가 표준으로 지원하는 PostGIS와 pg_trgm을 쓰고, 일반 PostgreSQL이라 어디로든 옮길 수 있다. 18은 최신 안정판이다(2026-12-10 확인).

DB를 두는 곳은 [0005](0005-hosting-on-aws.md)가 정한다. 오픈 전에는 서버 안의 `postgis/postgis:18-3.6` 컨테이너이고, 키운 뒤에는 RDS for PostgreSQL 18이다. 로컬·시험·운영이 같은 버전이라 덤프·복원으로 옮긴다.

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
