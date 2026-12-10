-- 5. 플랫폼·출연자·채널·프로그램·콘텐츠·근거(방문)
-- 표: platforms, people, channels, programs, program_hosts, media_items, media_people, visits, visit_menus

create table app.platforms (
  code text not null,
  name text not null,
  category text not null,
  home_url text,
  status text not null default 'active',
  ended_on date,
  terms_checked_on date,
  sort_order int not null default 0,
  created_by uuid,
  updated_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint platforms_pkey primary key (code),
  constraint platforms_code_check check (char_length(code) between 1 and 20),
  constraint platforms_name_check check (char_length(name) between 1 and 50),
  constraint platforms_category_check check (category in ('video', 'social', 'streaming', 'blog', 'broadcast', 'ott', 'podcast', 'web')),
  constraint platforms_home_url_check check (char_length(home_url) <= 200),
  constraint platforms_status_check check (status in ('active', 'ended'))
);

create table app.people (
  id bigint generated always as identity,
  public_id text not null,
  slug text not null,
  name text not null,
  deleted_at timestamptz,
  created_by uuid,
  updated_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint people_pkey primary key (id),
  constraint people_public_id_key unique (public_id),
  constraint people_public_id_check check (public_id ~ '^[a-z0-9]{10}$'),
  constraint people_slug_check check (char_length(slug) between 1 and 80),
  constraint people_name_check check (char_length(name) between 1 and 50 and name is nfc normalized)
);

create table app.channels (
  id bigint generated always as identity,
  platform_code text not null,
  external_id text,
  handle text,
  name text not null,
  owner_person_id bigint,
  deleted_at timestamptz,
  created_by uuid,
  updated_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint channels_pkey primary key (id),
  constraint channels_platform_code_check check (char_length(platform_code) between 1 and 20),
  constraint channels_external_id_check check (char_length(external_id) <= 100),
  constraint channels_handle_check check (char_length(handle) <= 100),
  constraint channels_name_check check (char_length(name) between 1 and 100 and name is nfc normalized)
);

create table app.programs (
  id bigint generated always as identity,
  channel_id bigint not null,
  name text not null,
  deleted_at timestamptz,
  created_by uuid,
  updated_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint programs_pkey primary key (id),
  constraint programs_name_check check (char_length(name) between 1 and 100 and name is nfc normalized)
);

create table app.program_hosts (
  program_id bigint,
  person_id bigint,
  created_by uuid,
  updated_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint program_hosts_pkey primary key (program_id, person_id)
);

create table app.media_items (
  id bigint generated always as identity,
  public_id text not null,
  platform_code text not null,
  channel_id bigint not null,
  program_id bigint,
  external_id text,
  url text not null,
  title text,
  published_on date not null,
  is_sponsored boolean not null default false,
  sponsor_note text,
  link_status text not null default 'ok',
  link_checked_at timestamptz,
  status text not null default 'draft',
  skip_reason text,
  skip_note text,
  deleted_at timestamptz,
  created_by uuid,
  updated_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint media_items_pkey primary key (id),
  constraint media_items_public_id_key unique (public_id),
  constraint media_items_public_id_check check (public_id ~ '^[a-z0-9]{10}$'),
  constraint media_items_platform_code_check check (char_length(platform_code) between 1 and 20),
  constraint media_items_external_id_check check (char_length(external_id) <= 100),
  constraint media_items_url_check check (char_length(url) between 1 and 500),
  constraint media_items_title_check check (char_length(title) <= 300),
  constraint media_items_sponsor_note_check check (char_length(sponsor_note) <= 200),
  constraint media_items_link_status_check check (link_status in ('ok', 'private', 'removed', 'platform_ended')),
  constraint media_items_status_check check (status in ('draft', 'done', 'skipped')),
  constraint media_items_skip_reason_check check (char_length(skip_reason) <= 30),
  constraint media_items_skip_note_check check (char_length(skip_note) <= 300)
);

create table app.media_people (
  media_item_id bigint,
  person_id bigint,
  role text not null default 'host',
  created_by uuid,
  updated_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint media_people_pkey primary key (media_item_id, person_id),
  constraint media_people_role_check check (role in ('host', 'guest'))
);

create table app.visits (
  id bigint generated always as identity,
  place_id bigint not null,
  media_item_id bigint not null,
  scene_sec int,
  summary text,
  submitted_by uuid,
  note text,
  status text not null default 'draft',
  skip_reason text,
  published_at timestamptz,
  deleted_at timestamptz,
  created_by uuid,
  updated_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint visits_pkey primary key (id),
  constraint visits_summary_check check (char_length(summary) <= 200),
  constraint visits_note_check check (char_length(note) <= 300),
  constraint visits_status_check check (status in ('draft', 'published', 'skipped', 'unlinked')),
  constraint visits_skip_reason_check check (char_length(skip_reason) <= 30),
  constraint visits_scene_sec_check check (scene_sec is null or scene_sec >= 0),
  constraint visits_published_check check ((status = 'published') = (published_at is not null) or status in ('unlinked', 'skipped')),
  constraint visits_skip_reason_required_check check (status not in ('skipped', 'unlinked') or skip_reason is not null)
);

create table app.visit_menus (
  id bigint generated always as identity,
  visit_id bigint not null,
  name text not null,
  size_code text,
  sort_order int not null default 0,
  created_by uuid,
  updated_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint visit_menus_pkey primary key (id),
  constraint visit_menus_name_check check (char_length(name) between 1 and 100 and name is nfc normalized),
  constraint visit_menus_size_code_check check (char_length(size_code) <= 10)
);

-- 외래 키
alter table app.platforms add constraint platforms_created_by_fkey foreign key (created_by) references app.users (id);
alter table app.platforms add constraint platforms_updated_by_fkey foreign key (updated_by) references app.users (id);
alter table app.people add constraint people_created_by_fkey foreign key (created_by) references app.users (id);
alter table app.people add constraint people_updated_by_fkey foreign key (updated_by) references app.users (id);
alter table app.channels add constraint channels_created_by_fkey foreign key (created_by) references app.users (id);
alter table app.channels add constraint channels_updated_by_fkey foreign key (updated_by) references app.users (id);
alter table app.programs add constraint programs_created_by_fkey foreign key (created_by) references app.users (id);
alter table app.programs add constraint programs_updated_by_fkey foreign key (updated_by) references app.users (id);
alter table app.program_hosts add constraint program_hosts_created_by_fkey foreign key (created_by) references app.users (id);
alter table app.program_hosts add constraint program_hosts_updated_by_fkey foreign key (updated_by) references app.users (id);
alter table app.media_items add constraint media_items_created_by_fkey foreign key (created_by) references app.users (id);
alter table app.media_items add constraint media_items_updated_by_fkey foreign key (updated_by) references app.users (id);
alter table app.media_people add constraint media_people_created_by_fkey foreign key (created_by) references app.users (id);
alter table app.media_people add constraint media_people_updated_by_fkey foreign key (updated_by) references app.users (id);
alter table app.visits add constraint visits_created_by_fkey foreign key (created_by) references app.users (id);
alter table app.visits add constraint visits_updated_by_fkey foreign key (updated_by) references app.users (id);
alter table app.visit_menus add constraint visit_menus_created_by_fkey foreign key (created_by) references app.users (id);
alter table app.visit_menus add constraint visit_menus_updated_by_fkey foreign key (updated_by) references app.users (id);
alter table app.channels add constraint channels_platform_code_fkey
  foreign key (platform_code) references app.platforms (code);
alter table app.channels add constraint channels_owner_person_id_fkey
  foreign key (owner_person_id) references app.people (id);
alter table app.programs add constraint programs_channel_id_fkey
  foreign key (channel_id) references app.channels (id);
alter table app.program_hosts add constraint program_hosts_program_id_fkey
  foreign key (program_id) references app.programs (id) on delete cascade;
alter table app.program_hosts add constraint program_hosts_person_id_fkey
  foreign key (person_id) references app.people (id);
alter table app.media_items add constraint media_items_platform_code_fkey
  foreign key (platform_code) references app.platforms (code);
alter table app.media_items add constraint media_items_channel_id_fkey
  foreign key (channel_id) references app.channels (id);
alter table app.media_items add constraint media_items_program_id_fkey
  foreign key (program_id) references app.programs (id);
alter table app.media_people add constraint media_people_media_item_id_fkey
  foreign key (media_item_id) references app.media_items (id) on delete cascade;
alter table app.media_people add constraint media_people_person_id_fkey
  foreign key (person_id) references app.people (id);
alter table app.visits add constraint visits_place_id_fkey
  foreign key (place_id) references app.places (id);
alter table app.visits add constraint visits_media_item_id_fkey
  foreign key (media_item_id) references app.media_items (id);
alter table app.visit_menus add constraint visit_menus_visit_id_fkey
  foreign key (visit_id) references app.visits (id) on delete cascade;
alter table app.visits add constraint visits_submitted_by_fkey
  foreign key (submitted_by) references app.users (id);

-- 인덱스
create unique index channels_platform_code_external_id_key on app.channels (platform_code, external_id);
create unique index media_items_platform_code_external_id_key on app.media_items (platform_code, external_id);
create index media_items_channel_id_published_on_idx on app.media_items (channel_id, published_on);
create index media_items_status_published_on_idx on app.media_items (status, published_on);
create index visits_media_item_id_idx on app.visits (media_item_id);
create index visits_place_id_status_idx on app.visits (place_id, status);
create unique index visits_place_id_media_item_id_key on app.visits (place_id, media_item_id) where deleted_at is null;

-- updated_at 트리거
create trigger platforms_set_updated_at before update on app.platforms
  for each row execute function app.set_updated_at();
create trigger people_set_updated_at before update on app.people
  for each row execute function app.set_updated_at();
create trigger channels_set_updated_at before update on app.channels
  for each row execute function app.set_updated_at();
create trigger programs_set_updated_at before update on app.programs
  for each row execute function app.set_updated_at();
create trigger program_hosts_set_updated_at before update on app.program_hosts
  for each row execute function app.set_updated_at();
create trigger media_items_set_updated_at before update on app.media_items
  for each row execute function app.set_updated_at();
create trigger media_people_set_updated_at before update on app.media_people
  for each row execute function app.set_updated_at();
create trigger visits_set_updated_at before update on app.visits
  for each row execute function app.set_updated_at();
create trigger visit_menus_set_updated_at before update on app.visit_menus
  for each row execute function app.set_updated_at();

-- 설명
comment on table app.platforms is '플랫폼 목록. 링크 해석 규칙은 코드(플랫폼별 parser와 테스트)에 둔다. Phase 1은 youtube 한 줄';
comment on column app.platforms.code is 'youtube, instagram, tiktok, naver_clip, xiaohongshu ...';
comment on column app.platforms.ended_on is '서비스 종료일. 종료돼도 기록은 남김';
comment on column app.platforms.terms_checked_on is '임베드·저장 약관을 마지막으로 확인한 날';
comment on table app.people is '출연자(유튜버·인플루언서·방송인·게스트). 한 사람이 여러 플랫폼 채널을 가짐';
comment on column app.people.public_id is '주소 /c/{public_id}/{slug} (출연자 페이지)';
comment on table app.channels is '유튜브 채널, 인스타그램·틱톡 계정, 블로그, 방송 채널, 매체';
comment on column app.channels.external_id is '플랫폼의 채널·계정 ID';
comment on column app.channels.handle is '@핸들, 방송사·매체 이름';
comment on column app.channels.owner_person_id is '채널 대표 출연자(선택)';
comment on column app.programs.name is '코너·시리즈·방송 프로그램 이름';
comment on table app.program_hosts is '프로그램 고정 출연자';
comment on table app.media_items is '근거의 출처 콘텐츠(Phase 1은 YouTube 영상). API 수치(조회수 등)는 저장하지 않음';
comment on column app.media_items.public_id is '주소 /v/{public_id} (이 콘텐츠 속 맛집)';
comment on column app.media_items.external_id is '플랫폼의 콘텐츠 ID(영상 번호, 게시물 코드 등)';
comment on column app.media_items.url is '정규화한 원본 주소';
comment on column app.media_items.title is '사람이 확인해 입력. 없는 플랫폼은 비움';
comment on column app.media_items.is_sponsored is '콘텐츠에 보이는 광고 표시만 근거';
comment on column app.media_items.status is '영상 단위 입력 상태. draft(입력 중) | done(입력 끝) | skipped(영상 전체 제외: 해외, 이해관계 등). 공개는 근거(visits.status) 단위';
comment on column app.media_items.skip_reason is 'skipped일 때. 공통 코드 skip_reason';
comment on table app.media_people is '콘텐츠별 출연자. 없으면 프로그램 고정 출연자 → 채널 대표 순';
comment on table app.visits is '근거 = 콘텐츠에 나온 가게(다녀감). 가게 1 : 근거 N, 콘텐츠 1 : 가게 N. 공개·제외·해제는 근거마다 정함(영상 하나의 가게 중 일부만 공개 가능). 해제는 지우지 않고 unlinked';
comment on column app.visits.scene_sec is '가게가 나오는 시각(초)';
comment on column app.visits.summary is '관리자가 쓴 한 줄 요약(먹은 메뉴·소개 내용). 영상 내용을 옮겨 적지 않음';
comment on column app.visits.submitted_by is '근거를 제보한 회원(공개 시 "제보: 닉네임")';
comment on column app.visits.status is 'draft | published(공개) | skipped(이 가게만 제외: 특정 불가 등) | unlinked(연결 오류로 해제)';
comment on column app.visits.skip_reason is 'skipped·unlinked일 때. 공통 코드 skip_reason';
comment on column app.visits.published_at is '처음 공개한 시각(새 영상 48시간 기준을 잼)';
comment on column app.visit_menus.size_code is '공통 코드 menu_size';
