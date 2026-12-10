-- 3. 회원·소셜 계정·역할·관리자·관리자 활동 기록(Phase 1은 운영자만)
-- 표: users, user_identities, roles, role_permissions, admins, admin_audit_logs

create table app.users (
  id uuid not null default gen_random_uuid(),
  public_id text not null,
  nickname text not null,
  locale text not null default 'ko',
  status text not null default 'active',
  withdrawn_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint users_pkey primary key (id),
  constraint users_public_id_key unique (public_id),
  constraint users_public_id_check check (public_id ~ '^[a-z0-9]{10}$'),
  constraint users_nickname_check check (char_length(nickname) between 1 and 30),
  constraint users_locale_check check (char_length(locale) between 1 and 10),
  constraint users_status_check check (status in ('active', 'withdrawn')),
  constraint users_withdrawn_check check ((status = 'withdrawn') = (withdrawn_at is not null))
);

create table app.user_identities (
  id bigint generated always as identity,
  user_id uuid not null,
  provider text not null,
  subject text not null,
  last_login_at timestamptz,
  deleted_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint user_identities_pkey primary key (id),
  constraint user_identities_provider_check check (provider in ('kakao', 'naver', 'google', 'apple')),
  constraint user_identities_subject_check check (char_length(subject) between 1 and 255)
);

create table app.roles (
  code text not null,
  name text not null,
  description text,
  is_system boolean not null default false,
  deleted_at timestamptz,
  created_by uuid,
  updated_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint roles_pkey primary key (code),
  constraint roles_code_check check (code ~ '^[a-z_]{1,30}$'),
  constraint roles_name_check check (char_length(name) between 1 and 50),
  constraint roles_description_check check (char_length(description) <= 200)
);

create table app.role_permissions (
  role_code text,
  permission text,
  created_by uuid,
  updated_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint role_permissions_pkey primary key (role_code, permission),
  constraint role_permissions_permission_check check (permission ~ '^[a-z_]+[.][a-z_]+$')
);

create table app.admins (
  id bigint generated always as identity,
  user_id uuid not null,
  role_code text not null,
  granted_by uuid,
  starts_at timestamptz not null,
  ends_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint admins_pkey primary key (id),
  constraint admins_period_check check (ends_at is null or ends_at > starts_at)
);

create table app.admin_audit_logs (
  id bigint generated always as identity,
  occurred_at timestamptz not null,
  admin_id uuid not null,
  action text not null,
  target_table text not null,
  target_id text not null,
  subject_user_id uuid,
  client_ip inet not null,
  reason text,
  detail jsonb,
  created_at timestamptz not null default now(),
  constraint admin_audit_logs_pkey primary key (id),
  constraint admin_audit_logs_action_check check (char_length(action) between 1 and 30),
  constraint admin_audit_logs_target_table_check check (char_length(target_table) between 1 and 40),
  constraint admin_audit_logs_target_id_check check (char_length(target_id) between 1 and 40),
  constraint admin_audit_logs_reason_check check (char_length(reason) between 1 and 200),
  constraint admin_audit_logs_export_reason_check check (action <> 'export' or reason is not null)
);

-- 외래 키
alter table app.common_codes add constraint common_codes_created_by_fkey foreign key (created_by) references app.users (id);
alter table app.common_codes add constraint common_codes_updated_by_fkey foreign key (updated_by) references app.users (id);
alter table app.common_code_labels add constraint common_code_labels_created_by_fkey foreign key (created_by) references app.users (id);
alter table app.common_code_labels add constraint common_code_labels_updated_by_fkey foreign key (updated_by) references app.users (id);
alter table app.site_settings add constraint site_settings_created_by_fkey foreign key (created_by) references app.users (id);
alter table app.site_settings add constraint site_settings_updated_by_fkey foreign key (updated_by) references app.users (id);
alter table app.site_documents add constraint site_documents_created_by_fkey foreign key (created_by) references app.users (id);
alter table app.site_documents add constraint site_documents_updated_by_fkey foreign key (updated_by) references app.users (id);
alter table app.message_templates add constraint message_templates_created_by_fkey foreign key (created_by) references app.users (id);
alter table app.message_templates add constraint message_templates_updated_by_fkey foreign key (updated_by) references app.users (id);
alter table app.blocked_terms add constraint blocked_terms_updated_by_fkey foreign key (updated_by) references app.users (id);
alter table app.roles add constraint roles_created_by_fkey foreign key (created_by) references app.users (id);
alter table app.roles add constraint roles_updated_by_fkey foreign key (updated_by) references app.users (id);
alter table app.role_permissions add constraint role_permissions_created_by_fkey foreign key (created_by) references app.users (id);
alter table app.role_permissions add constraint role_permissions_updated_by_fkey foreign key (updated_by) references app.users (id);
alter table app.blocked_terms add constraint blocked_terms_created_by_fkey
  foreign key (created_by) references app.users (id);
alter table app.admins add constraint admins_user_id_fkey
  foreign key (user_id) references app.users (id);
alter table app.admins add constraint admins_role_code_fkey
  foreign key (role_code) references app.roles (code);
alter table app.role_permissions add constraint role_permissions_role_code_fkey
  foreign key (role_code) references app.roles (code) on delete cascade;
alter table app.user_identities add constraint user_identities_user_id_fkey
  foreign key (user_id) references app.users (id);
alter table app.admins add constraint admins_granted_by_fkey
  foreign key (granted_by) references app.users (id);
alter table app.admin_audit_logs add constraint admin_audit_logs_admin_id_fkey
  foreign key (admin_id) references app.users (id);

-- 인덱스
create index user_identities_user_id_idx on app.user_identities (user_id);
create index admin_audit_logs_target_table_target_id_idx on app.admin_audit_logs (target_table, target_id);
create index admin_audit_logs_admin_id_occurred_at_idx on app.admin_audit_logs (admin_id, occurred_at);
create index admin_audit_logs_subject_user_id_occurred_at_idx on app.admin_audit_logs (subject_user_id, occurred_at);
create unique index admins_user_id_active_key on app.admins (user_id) where ends_at is null;
create unique index user_identities_provider_subject_key on app.user_identities (provider, subject) where deleted_at is null;

-- updated_at 트리거
create trigger users_set_updated_at before update on app.users
  for each row execute function app.set_updated_at();
create trigger user_identities_set_updated_at before update on app.user_identities
  for each row execute function app.set_updated_at();
create trigger roles_set_updated_at before update on app.roles
  for each row execute function app.set_updated_at();
create trigger role_permissions_set_updated_at before update on app.role_permissions
  for each row execute function app.set_updated_at();
create trigger admins_set_updated_at before update on app.admins
  for each row execute function app.set_updated_at();

-- 설명
comment on column app.users.id is '우리가 만든 회원 번호. 로그인 서비스와 무관하게 바뀌지 않음. 회원 식별은 이 번호로만 하고 이메일에 기대지 않음. 탈퇴해도 행은 남김';
comment on column app.users.public_id is '주소 /u/{public_id}. 화면·공개 API에는 이것만';
comment on column app.users.withdrawn_at is '탈퇴 시각. 탈퇴하면 익명화하고 행은 남김';
comment on table app.user_identities is '회원 1 : 소셜 계정 N. 로그인하면 (provider, subject)로 회원을 찾는다. 같은 사람의 여러 로그인은 자동으로 합치지 않고 로그인한 상태에서 직접 연결. Phase 1은 운영자만 등록(가입 자동 생성 없음)';
comment on column app.user_identities.subject is '그 로그인 서비스가 준 사용자 번호(OIDC sub 등). 이메일은 저장하지 않음';
comment on column app.user_identities.deleted_at is '연결 해제·탈퇴 시각. 행은 남기고 subject는 탈퇴 때 지움';
comment on table app.roles is '역할 기반 접근 제어(RBAC)의 역할. 역할을 더하는 데 배포가 필요 없음';
comment on column app.roles.is_system is 'owner처럼 지우거나 권한을 뺄 수 없는 기본 역할';
comment on table app.role_permissions is '역할과 권한의 연결. 바꾸면 활동 기록에 남기고 3년 보관';
comment on column app.role_permissions.permission is '자원.동작(Google IAM 이름 형식). 권한 목록 자체는 코드에 있고, 서버가 모르는 이름은 저장 전에 거부';
comment on table app.admins is '관리자 지정 이력. 해제는 ends_at을 채우고, 다시 지정하면 새 행(권한 부여·말소 기록 3년 보관). 2단계 인증은 인증 장';
comment on column app.admins.user_id is '부분 고유: ends_at IS NULL(활성 지정은 한 사람에 하나)';
comment on column app.admins.role_code is 'roles.code. 기본 역할 owner(소유자)·operator(운영자)';
comment on column app.admins.ends_at is '관리자 해제 시각';
comment on table app.admin_audit_logs is '관리자 접속기록(개인정보의 안전성 확보조치 기준). 쌓기만 하고 고치거나 지우지 않음(트리거로 UPDATE·DELETE 거부). 3년 보관(권한 기록 3년, 접속기록 2년 이상 중 긴 쪽), 매일 보존 잠금 버킷에 별도 백업';
comment on column app.admin_audit_logs.action is 'view | export | publish | skip | hide | temp_block | restrict | edit | grant | revoke 등. 개인정보 조회·내보내기도 남김';
comment on column app.admin_audit_logs.subject_user_id is '처리한 정보주체(회원 개인정보를 다룬 경우). 고시의 접속기록 항목';
comment on column app.admin_audit_logs.client_ip is '운영자 접속지. 고시의 접속기록 항목(정보주체인 일반 사용자 IP는 어디에도 남기지 않음)';
comment on column app.admin_audit_logs.reason is '내보내기·대량 조회 사유';
comment on column app.admin_audit_logs.detail is '고치기 전·후 값(before, after). 변경 이력 화면과 되돌리기에 씀. 개인정보 값은 넣지 않고 가림';
-- 관리자 활동 기록은 쌓기만 한다(개인정보의 안전성 확보조치 기준)
create trigger admin_audit_logs_append_only before update or delete on app.admin_audit_logs
  for each row execute function app.reject_change();
