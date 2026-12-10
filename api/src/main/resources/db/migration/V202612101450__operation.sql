-- 6. 입력 대기열·문의·가게 관계자 확인·노출 조치·메일 발송함·정기 작업 기록·행동 로그
-- 표: intake_queue, inquiries, owner_verifications, place_restrictions, mail_outbox, sync_runs, event_logs

create table app.intake_queue (
  id bigint generated always as identity,
  url text not null,
  platform_code text,
  external_id text,
  status text not null default 'waiting',
  source text not null,
  submitted_by uuid not null,
  inquiry_id bigint,
  claimed_by uuid,
  claimed_at timestamptz,
  media_item_id bigint,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint intake_queue_pkey primary key (id),
  constraint intake_queue_url_check check (char_length(url) between 1 and 500),
  constraint intake_queue_platform_code_check check (char_length(platform_code) <= 20),
  constraint intake_queue_external_id_check check (char_length(external_id) <= 100),
  constraint intake_queue_status_check check (status in ('waiting', 'in_progress', 'published', 'skipped')),
  constraint intake_queue_source_check check (source in ('admin', 'member')),
  constraint intake_queue_claim_check check ((claimed_by is null) = (claimed_at is null))
);

create table app.inquiries (
  id bigint generated always as identity,
  place_id bigint,
  requester_type text not null,
  user_id uuid,
  type_code text not null,
  body text not null,
  link_url text,
  reply_email text,
  reply_email_purge_on date,
  privacy_kind text,
  verified_at timestamptz,
  status text not null default 'new',
  due_on date,
  admin_memo text,
  handled_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint inquiries_pkey primary key (id),
  constraint inquiries_requester_type_check check (requester_type in ('visitor', 'member', 'owner')),
  constraint inquiries_type_code_check check (char_length(type_code) between 1 and 30),
  constraint inquiries_body_check check (char_length(body) between 1 and 1000),
  constraint inquiries_link_url_check check (char_length(link_url) <= 500),
  constraint inquiries_reply_email_check check (char_length(reply_email) <= 254),
  constraint inquiries_privacy_kind_check check (privacy_kind in ('access', 'correction', 'deletion', 'suspension')),
  constraint inquiries_status_check check (status in ('new', 'in_progress', 'done', 'rejected')),
  constraint inquiries_admin_memo_check check (char_length(admin_memo) <= 500),
  constraint inquiries_privacy_due_check check (privacy_kind is null or due_on is not null)
);

create table app.owner_verifications (
  id bigint generated always as identity,
  place_id bigint not null,
  inquiry_id bigint not null,
  method text not null,
  verified_by uuid not null,
  verified_on date not null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint owner_verifications_pkey primary key (id),
  constraint owner_verifications_method_check check (char_length(method) between 1 and 20)
);

create table app.place_restrictions (
  id bigint generated always as identity,
  place_id bigint not null,
  kind text not null,
  reason_code text not null,
  inquiry_id bigint,
  starts_at timestamptz not null,
  ends_at timestamptz,
  approved_by uuid not null,
  ended_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint place_restrictions_pkey primary key (id),
  constraint place_restrictions_kind_check check (kind in ('ranking_excluded', 'reviews_closed', 'hidden')),
  constraint place_restrictions_reason_code_check check (char_length(reason_code) between 1 and 30),
  constraint place_restrictions_period_check check (ends_at is null or ends_at > starts_at),
  constraint place_restrictions_hidden_period_check check (kind <> 'hidden' or ends_at is null or ends_at <= starts_at + interval '90 days'),
  constraint place_restrictions_hidden_reason_check check (kind <> 'hidden' or ends_at is not null or reason_code in ('privacy', 'safety', 'legal', 'evidence_gone'))
);

create table app.mail_outbox (
  id bigint generated always as identity,
  template text not null,
  to_email text not null,
  payload jsonb not null,
  status text not null default 'queued',
  attempts smallint not null default 0,
  next_attempt_at timestamptz not null,
  sent_at timestamptz,
  last_error text,
  purge_after timestamptz,
  template_id bigint,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint mail_outbox_pkey primary key (id),
  constraint mail_outbox_template_check check (char_length(template) between 1 and 40),
  constraint mail_outbox_to_email_check check (char_length(to_email) between 3 and 254),
  constraint mail_outbox_status_check check (status in ('queued', 'sent', 'failed')),
  constraint mail_outbox_attempts_check check (attempts between 0 and 10),
  constraint mail_outbox_last_error_check check (char_length(last_error) <= 500)
);

create table app.sync_runs (
  id bigint generated always as identity,
  job text not null,
  started_at timestamptz not null,
  finished_at timestamptz,
  inserted_count int,
  updated_count int,
  closed_count int,
  status text not null,
  error text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint sync_runs_pkey primary key (id),
  constraint sync_runs_job_check check (job in ('license', 'juso', 'map_tiles', 'backup', 'link_check')),
  constraint sync_runs_status_check check (status in ('running', 'ok', 'failed')),
  constraint sync_runs_error_check check (char_length(error) <= 1000)
);

create table app.event_logs (
  id bigint generated always as identity,
  occurred_at timestamptz not null,
  event_type text not null,
  anon_id uuid,
  user_id uuid,
  device text,
  place_id bigint,
  list_id bigint,
  entry text,
  props jsonb,
  created_at timestamptz not null default now(),
  constraint event_logs_pkey primary key (id, occurred_at),
  constraint event_logs_event_type_check check (char_length(event_type) between 1 and 40),
  constraint event_logs_device_check check (char_length(device) <= 10),
  constraint event_logs_entry_check check (entry in ('search', 'video_link', 'map', 'share', 'direct'))
);

-- 외래 키
alter table app.place_status_events add constraint place_status_events_inquiry_id_fkey
  foreign key (inquiry_id) references app.inquiries (id);
alter table app.place_status_events add constraint place_status_events_sync_run_id_fkey
  foreign key (sync_run_id) references app.sync_runs (id);
alter table app.mail_outbox add constraint mail_outbox_template_id_fkey
  foreign key (template_id) references app.message_templates (id);
alter table app.intake_queue add constraint intake_queue_platform_code_fkey
  foreign key (platform_code) references app.platforms (code);
alter table app.intake_queue add constraint intake_queue_claimed_by_fkey
  foreign key (claimed_by) references app.users (id);
alter table app.intake_queue add constraint intake_queue_media_item_id_fkey
  foreign key (media_item_id) references app.media_items (id);
alter table app.intake_queue add constraint intake_queue_submitted_by_fkey
  foreign key (submitted_by) references app.users (id);
alter table app.intake_queue add constraint intake_queue_inquiry_id_fkey
  foreign key (inquiry_id) references app.inquiries (id);
alter table app.inquiries add constraint inquiries_place_id_fkey
  foreign key (place_id) references app.places (id);
alter table app.inquiries add constraint inquiries_user_id_fkey
  foreign key (user_id) references app.users (id);
alter table app.inquiries add constraint inquiries_handled_by_fkey
  foreign key (handled_by) references app.users (id);
alter table app.owner_verifications add constraint owner_verifications_place_id_fkey
  foreign key (place_id) references app.places (id);
alter table app.owner_verifications add constraint owner_verifications_inquiry_id_fkey
  foreign key (inquiry_id) references app.inquiries (id);
alter table app.owner_verifications add constraint owner_verifications_verified_by_fkey
  foreign key (verified_by) references app.users (id);
alter table app.place_restrictions add constraint place_restrictions_place_id_fkey
  foreign key (place_id) references app.places (id);
alter table app.place_restrictions add constraint place_restrictions_inquiry_id_fkey
  foreign key (inquiry_id) references app.inquiries (id);
alter table app.place_restrictions add constraint place_restrictions_approved_by_fkey
  foreign key (approved_by) references app.users (id);
alter table app.place_restrictions add constraint place_restrictions_ended_by_fkey
  foreign key (ended_by) references app.users (id);

-- 인덱스
create index intake_queue_platform_code_external_id_idx on app.intake_queue (platform_code, external_id);
create index intake_queue_status_id_idx on app.intake_queue (status, id);
create index event_logs_event_type_occurred_at_idx on app.event_logs (event_type, occurred_at);
create index mail_outbox_status_next_attempt_at_idx on app.mail_outbox (status, next_attempt_at);

-- updated_at 트리거
create trigger intake_queue_set_updated_at before update on app.intake_queue
  for each row execute function app.set_updated_at();
create trigger inquiries_set_updated_at before update on app.inquiries
  for each row execute function app.set_updated_at();
create trigger owner_verifications_set_updated_at before update on app.owner_verifications
  for each row execute function app.set_updated_at();
create trigger place_restrictions_set_updated_at before update on app.place_restrictions
  for each row execute function app.set_updated_at();
create trigger mail_outbox_set_updated_at before update on app.mail_outbox
  for each row execute function app.set_updated_at();
create trigger sync_runs_set_updated_at before update on app.sync_runs
  for each row execute function app.set_updated_at();

-- 설명
comment on table app.intake_queue is '근거 입력 대기열. 휴대폰 공유·붙여넣기로 모으고 데스크톱에서 입력';
comment on column app.intake_queue.url is '모아 둔 콘텐츠 주소(정규화)';
comment on column app.intake_queue.platform_code is '주소 규칙으로 알아낸 플랫폼';
comment on column app.intake_queue.source is 'admin | member(회원 제보)';
comment on column app.intake_queue.submitted_by is '넣은 사람(관리자도 회원)';
comment on column app.intake_queue.inquiry_id is '회원 제보 문의에서 왔으면';
comment on column app.intake_queue.claimed_by is '입력 중인 관리자. 30분 저장 없으면 풀림';
comment on column app.intake_queue.media_item_id is '입력을 시작하면 연결';
comment on table app.inquiries is '제보와 가게 관계자 문의를 한 표로. 개인정보 요청은 privacy_kind가 있는 행이고 접수일부터 10일 안이 기한(due_on). IP는 저장하지 않음';
comment on column app.inquiries.place_id is '가게 관련이면 가게';
comment on column app.inquiries.requester_type is 'visitor(비로그인) | member | owner(가게 관계자)';
comment on column app.inquiries.user_id is '로그인한 회원이면';
comment on column app.inquiries.type_code is '공통 코드 inquiry_type: 정보 오류, 근거 연결 오류, 리뷰 삭제 요청, 조작 신고, 순위 이의, 노출 제외 요청, 권리자 요청(출연자·소속사), 광고 문의, 영상 제보, 서비스 제보, 개인정보 요청(열람·정정·삭제·처리정지, 10일 이내)';
comment on column app.inquiries.link_url is '허용 사이트 주소만';
comment on column app.inquiries.reply_email is '회신용. reply_email_purge_on에 지움';
comment on column app.inquiries.privacy_kind is '개인정보 요청이면 열람·정정·삭제·처리정지';
comment on column app.inquiries.verified_at is '개인정보 요청 본인 확인 시각(회신 이메일 확인 링크, Phase 2는 로그인 세션)';
comment on column app.inquiries.due_on is '유형별 목표 기한';
comment on table app.owner_verifications is '가게 관계자 확인 결과만. 서류 사진은 확인 즉시 지우고 저장하지 않음';
comment on column app.owner_verifications.method is 'business_license(사업자등록증 대조)';
comment on table app.place_restrictions is '노출 제한(약한 것부터 단계). 유지가 원칙이고 조치는 공개한 기준대로만';
comment on column app.place_restrictions.reason_code is '공통 코드 restriction_reason: business_load, review_attack, closure, privacy, safety, legal, evidence_gone';
comment on column app.place_restrictions.ends_at is '기간 숨김은 90일 이내. 기간 없는 hidden은 예외 사유만. 일찍 풀면 그 시각으로 당김';
comment on column app.place_restrictions.ended_by is '일찍 푼 관리자';
comment on table app.event_logs is '행동 로그. Phase 1은 파티션 없는 표, 행이 1천만 건을 넘거나 삭제가 느려지면 occurred_at 월별 파티션으로 바꿈(기본 키에 occurred_at을 미리 넣어 둠). 원본 14개월 보관 뒤 삭제, 지우기 전 event_monthly_stats에 월별 집계(2026-12-10 사용자 결정). API는 메모리 버퍼에 모아 몇 초마다 묶어 넣는다. 쌓기만 하는 표라 외래 키 없이 번호만 둔다';
comment on column app.event_logs.anon_id is '브라우저·앱 익명 ID';
comment on column app.event_logs.user_id is '탈퇴 시 비움';
comment on column app.event_logs.entry is '들어온 길';
comment on column app.event_logs.props is '정해진 보충 값만(길찾기 앱 종류 등). 위치는 넣지 않음';
comment on table app.sync_runs is '정기 작업 실행 기록. 실패하면 오류 로그로 알림';
comment on column app.sync_runs.job is '인허가 동기화, 도로명주소, 지도 파일 생성, 매일 백업, 근거 링크 점검';
comment on table app.mail_outbox is '보낼 메일 목록(트랜잭션 아웃박스). 요청은 같은 트랜잭션에서 이 표에 쓰기만 하고, Job이 Mailgun으로 보내며 실패하면 늘어나는 간격으로 다시 시도. Mailgun이 멈춰도 문의 접수는 실패하지 않음';
comment on column app.mail_outbox.template is '메일 종류(문의 회신, 운영자 요약 등)';
comment on column app.mail_outbox.to_email is '받는 주소. 보낸 뒤 7일이 지나면 지움(purge_after)';
comment on column app.mail_outbox.payload is '본문을 채울 값. 개인정보는 필요한 것만';
comment on column app.mail_outbox.purge_after is '이 시각이 지나면 행을 지움(받는 주소 보관 최소화)';
comment on column app.mail_outbox.template_id is '보낼 때 쓴 메일 템플릿 판';
