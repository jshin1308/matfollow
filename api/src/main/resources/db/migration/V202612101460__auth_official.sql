-- 7. 로그인 공식 표: Spring Session JDBC(4.2.0)와 Spring Security WebAuthn(7.2.0)의 PostgreSQL 스키마를 그대로 옮긴다.
-- 앱 표(app)와 섞지 않고 auth 스키마에 둔다(결정 기록 0009). 라이브러리를 올릴 때 공식 스키마가 바뀌었는지 확인한다.
--   spring-session-jdbc: org/springframework/session/jdbc/schema-postgresql.sql
--   spring-security-web: org/springframework/security/user-entities-schema.sql, user-credentials-schema-postgres.sql
-- 공식 스키마 그대로라 varchar·timestamp(시간대 없음)가 있다. 이 표에만 예외로 둔다.

create schema auth;

create table auth.spring_session (
  primary_id char(36) not null,
  session_id char(36) not null,
  creation_time bigint not null,
  last_access_time bigint not null,
  max_inactive_interval int not null,
  expiry_time bigint not null,
  principal_name varchar(100),
  constraint spring_session_pk primary key (primary_id)
);

create unique index spring_session_ix1 on auth.spring_session (session_id);
create index spring_session_ix2 on auth.spring_session (expiry_time);
create index spring_session_ix3 on auth.spring_session (principal_name);

create table auth.spring_session_attributes (
  session_primary_id char(36) not null,
  attribute_name varchar(200) not null,
  attribute_bytes bytea not null,
  constraint spring_session_attributes_pk primary key (session_primary_id, attribute_name),
  constraint spring_session_attributes_fk foreign key (session_primary_id)
    references auth.spring_session (primary_id) on delete cascade
);

create table auth.user_entities (
  id varchar(1000) not null,
  name varchar(100) not null,
  display_name varchar(200),
  primary key (id)
);

create table auth.user_credentials (
  credential_id varchar(1000) not null,
  user_entity_user_id varchar(1000) not null,
  public_key bytea not null,
  signature_count bigint,
  uv_initialized boolean,
  backup_eligible boolean not null,
  authenticator_transports varchar(1000),
  public_key_credential_type varchar(100),
  backup_state boolean not null,
  attestation_object bytea,
  attestation_client_data_json bytea,
  created timestamp,
  last_used timestamp,
  label varchar(1000) not null,
  primary key (credential_id)
);

comment on schema auth is '로그인 공식 표(Spring Session JDBC, Spring Security WebAuthn). 세션 표는 짧게 살고 로그인 정보를 담아 별도 백업에서 뺀다';
