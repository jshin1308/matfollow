-- 2. 공통 코드·사이트 설정·문서·메일 견본·금칙어
-- 표: common_codes, common_code_labels, site_settings, site_documents, message_templates, blocked_terms

create table app.common_codes (
  group_code text,
  code text,
  parent_code text,
  sort_order int not null,
  is_active boolean not null default true,
  created_by uuid,
  updated_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint common_codes_pkey primary key (group_code, code),
  constraint common_codes_group_code_check check (char_length(group_code) between 1 and 30),
  constraint common_codes_code_check check (char_length(code) between 1 and 30),
  constraint common_codes_parent_code_check check (char_length(parent_code) <= 30)
);

create table app.common_code_labels (
  group_code text,
  code text,
  lang text,
  label text not null,
  created_by uuid,
  updated_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint common_code_labels_pkey primary key (group_code, code, lang),
  constraint common_code_labels_group_code_check check (char_length(group_code) between 1 and 30),
  constraint common_code_labels_code_check check (char_length(code) between 1 and 30),
  constraint common_code_labels_lang_check check (char_length(lang) between 1 and 10),
  constraint common_code_labels_label_check check (char_length(label) between 1 and 100)
);

create table app.site_settings (
  key text not null,
  value jsonb not null,
  created_by uuid,
  updated_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint site_settings_pkey primary key (key),
  constraint site_settings_key_check check (char_length(key) between 1 and 50)
);

create table app.site_documents (
  id bigint generated always as identity,
  kind text not null,
  lang text not null default 'ko',
  version int not null,
  body text not null,
  published_at timestamptz,
  effective_on date,
  created_by uuid,
  updated_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint site_documents_pkey primary key (id),
  constraint site_documents_kind_check check (kind in ('terms', 'privacy', 'review_policy', 'notice')),
  constraint site_documents_lang_check check (char_length(lang) between 1 and 10),
  constraint site_documents_version_check check (version >= 1)
);

create table app.message_templates (
  id bigint generated always as identity,
  code text not null,
  channel text not null default 'mail',
  lang text not null default 'ko',
  version int not null,
  subject text not null,
  body text not null,
  published_at timestamptz,
  created_by uuid,
  updated_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint message_templates_pkey primary key (id),
  constraint message_templates_code_check check (code ~ '^[a-z_]{1,40}$'),
  constraint message_templates_channel_check check (channel in ('mail')),
  constraint message_templates_lang_check check (char_length(lang) between 2 and 10),
  constraint message_templates_version_check check (version >= 1),
  constraint message_templates_subject_check check (char_length(subject) between 1 and 200),
  constraint message_templates_body_check check (char_length(body) between 1 and 10000)
);

create table app.blocked_terms (
  id bigint generated always as identity,
  kind text not null,
  term text not null,
  note text,
  created_by uuid,
  deleted_at timestamptz,
  updated_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint blocked_terms_pkey primary key (id),
  constraint blocked_terms_kind_check check (kind in ('forbidden_phrase', 'spam')),
  constraint blocked_terms_term_check check (char_length(term) between 1 and 100 and term is nfc normalized),
  constraint blocked_terms_note_check check (char_length(note) <= 200)
);

-- 외래 키
alter table app.common_code_labels add constraint common_code_labels_group_code_code_fkey
  foreign key (group_code, code) references app.common_codes (group_code, code) on delete cascade;

-- 인덱스
create unique index site_documents_kind_lang_version_key on app.site_documents (kind, lang, version);
create unique index message_templates_code_channel_lang_version_key on app.message_templates (code, channel, lang, version);
create unique index blocked_terms_kind_term_key on app.blocked_terms (kind, term) where deleted_at is null;

-- updated_at 트리거
create trigger common_codes_set_updated_at before update on app.common_codes
  for each row execute function app.set_updated_at();
create trigger common_code_labels_set_updated_at before update on app.common_code_labels
  for each row execute function app.set_updated_at();
create trigger site_settings_set_updated_at before update on app.site_settings
  for each row execute function app.set_updated_at();
create trigger site_documents_set_updated_at before update on app.site_documents
  for each row execute function app.set_updated_at();
create trigger message_templates_set_updated_at before update on app.message_templates
  for each row execute function app.set_updated_at();
create trigger blocked_terms_set_updated_at before update on app.blocked_terms
  for each row execute function app.set_updated_at();

-- 설명
comment on column app.common_codes.parent_code is '업태 → 업종 같은 상위 코드';
comment on column app.common_code_labels.lang is 'BCP 47';
comment on column app.site_documents.published_at is '게시 뒤에는 고치지 않고 새 버전';
comment on table app.message_templates is '메일 템플릿(종류 × 채널 × 언어 × 판). 운영자가 관리자 화면에서 고침';
comment on column app.message_templates.code is '메일 종류(inquiry_reply, privacy_verify, daily_summary 등)';
comment on column app.message_templates.channel is '채널. 알림함·푸시는 Phase 2에 더함';
comment on column app.message_templates.lang is 'BCP 47';
comment on column app.message_templates.body is '{{이름}} 자리표시자. 화면은 미리보기·시험 발송 제공';
comment on column app.message_templates.published_at is '게시 뒤에는 고치지 않고 새 판';
comment on column app.blocked_terms.kind is 'forbidden_phrase(화면 문구에 쓰면 안 되는 표현, 예: ○○ 추천) | spam(제보·문의 스팸 단어)';
