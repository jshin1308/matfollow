-- 로컬·시험 DB 전용: API가 실행 중에 쓰는 역할을 만든다(결정 기록 0008).
-- 표는 마이그레이션 역할(컨테이너의 기본 사용자)이 소유하고, 이 역할은 마이그레이션이 GRANT한 권한만 갖는다.
-- 운영(RDS)에서는 같은 이름의 역할을 Secrets Manager의 비밀번호로 따로 만든다. 이 비밀번호는 로컬 컨테이너 밖에서 쓰지 않는다.
create role matfollow_app login password 'matfollow_app';
