-- 운영자 초대(F-15, 결정 기록 0022). 소유자가 역할을 정해 1회용 초대 링크를 만들고, 받은 사람이 그 링크로 소셜 로그인하면
-- 회원·소셜 계정 연결·관리자 지정이 한 번에 생긴다. 토큰은 저장하지 않고 SHA-256 해시만 둔다(OWASP Forgot Password Cheat Sheet의
-- 토큰 저장 방식과 같음). 쓰거나 취소하거나 만료되면 다시 쓸 수 없다.
create table app.admin_invitations (
  id bigint generated always as identity,
  token_hash bytea not null,
  role_code text not null,
  nickname text not null,
  created_by uuid not null,
  expires_at timestamptz not null,
  accepted_at timestamptz,
  accepted_user_id uuid,
  revoked_at timestamptz,
  revoked_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint admin_invitations_pkey primary key (id),
  constraint admin_invitations_token_hash_key unique (token_hash),
  constraint admin_invitations_token_hash_check check (octet_length(token_hash) = 32),
  constraint admin_invitations_nickname_check check (char_length(nickname) between 1 and 30),
  constraint admin_invitations_period_check check (expires_at > created_at),
  constraint admin_invitations_accepted_check check ((accepted_at is null) = (accepted_user_id is null)),
  constraint admin_invitations_revoked_check check ((revoked_at is null) = (revoked_by is null)),
  constraint admin_invitations_single_end_check check (accepted_at is null or revoked_at is null),
  constraint admin_invitations_role_code_fkey foreign key (role_code) references app.roles (code),
  constraint admin_invitations_created_by_fkey foreign key (created_by) references app.users (id),
  constraint admin_invitations_accepted_user_id_fkey foreign key (accepted_user_id) references app.users (id),
  constraint admin_invitations_revoked_by_fkey foreign key (revoked_by) references app.users (id)
);

create trigger admin_invitations_set_updated_at before update on app.admin_invitations
  for each row execute function app.set_updated_at();

grant select, insert, update on app.admin_invitations to ${app_role};

comment on table app.admin_invitations is '운영자 초대. 1회용, 역할 하나에 묶임, 7일 만료. 토큰 원문은 만들 때 한 번만 보여 주고 저장하지 않음';
comment on column app.admin_invitations.token_hash is '초대 토큰(256비트 난수)의 SHA-256';
comment on column app.admin_invitations.nickname is '등록될 운영자의 화면 이름(users.nickname). 소유자가 정함';
