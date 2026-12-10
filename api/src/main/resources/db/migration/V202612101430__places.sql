-- 4. 가게·인허가·영업 상태 이력
-- 표: license_places, places, place_names, place_hours, place_links, place_license_candidates, place_status_events

create table app.license_places (
  mgmt_no text not null,
  service_code text not null,
  name text not null,
  search_key text generated always as (app.search_key(name)) stored,
  road_address text,
  jibun_address text,
  category_name text,
  is_open boolean not null,
  status_name text,
  licensed_on date,
  closed_on date,
  geom geography(point, 4326),
  source_updated_at timestamptz,
  synced_at timestamptz not null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint license_places_pkey primary key (mgmt_no),
  constraint license_places_mgmt_no_check check (char_length(mgmt_no) between 1 and 40),
  constraint license_places_service_code_check check (service_code in ('general_restaurant', 'rest_restaurant', 'bakery')),
  constraint license_places_name_check check (char_length(name) between 1 and 100 and name is nfc normalized),
  constraint license_places_road_address_check check (char_length(road_address) <= 300),
  constraint license_places_jibun_address_check check (char_length(jibun_address) <= 300),
  constraint license_places_category_name_check check (char_length(category_name) <= 50),
  constraint license_places_status_name_check check (char_length(status_name) <= 20)
);

create table app.places (
  id bigint generated always as identity,
  public_id text not null,
  slug text not null,
  source text not null,
  license_mgmt_no text,
  name text not null,
  search_key text generated always as (app.search_key(name)) stored,
  initials_key text generated always as (app.hangul_initials(app.search_key(name))) stored,
  country_code text not null default 'KR',
  admin_area text,
  locality text,
  sigungu_code text,
  address text not null,
  geom geography(point, 4326),
  coord_source text,
  timezone text not null default 'Asia/Seoul',
  business_type text,
  food_group text,
  status text not null default 'open',
  status_source text,
  closed_on date,
  verified_at timestamptz,
  owner_changed_on date,
  deleted_at timestamptz,
  created_by uuid,
  updated_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint places_pkey primary key (id),
  constraint places_public_id_key unique (public_id),
  constraint places_public_id_check check (public_id ~ '^[a-z0-9]{10}$'),
  constraint places_slug_check check (char_length(slug) between 1 and 120),
  constraint places_source_check check (source in ('license', 'manual')),
  constraint places_license_mgmt_no_check check (char_length(license_mgmt_no) <= 40),
  constraint places_name_check check (char_length(name) between 1 and 100 and name is nfc normalized),
  constraint places_country_code_check check (country_code ~ '^[A-Z]{2}$'),
  constraint places_admin_area_check check (char_length(admin_area) <= 50),
  constraint places_locality_check check (char_length(locality) <= 50),
  constraint places_sigungu_code_check check (sigungu_code ~ '^[0-9]{5}$'),
  constraint places_address_check check (char_length(address) between 1 and 300),
  constraint places_coord_source_check check (coord_source in ('license', 'juso', 'nominatim', 'manual')),
  constraint places_timezone_check check (char_length(timezone) between 1 and 40),
  constraint places_business_type_check check (char_length(business_type) <= 30),
  constraint places_food_group_check check (char_length(food_group) <= 30),
  constraint places_status_check check (status in ('open', 'closed', 'unknown')),
  constraint places_status_source_check check (status_source in ('license', 'submission', 'admin'))
);

create table app.place_names (
  id bigint generated always as identity,
  place_id bigint not null,
  name text not null,
  search_key text generated always as (app.search_key(name)) stored,
  initials_key text generated always as (app.hangul_initials(app.search_key(name))) stored,
  kind text not null,
  lang text,
  created_by uuid,
  updated_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint place_names_pkey primary key (id),
  constraint place_names_name_check check (char_length(name) between 1 and 100 and name is nfc normalized),
  constraint place_names_kind_check check (kind in ('alias', 'translation')),
  constraint place_names_lang_check check (char_length(lang) <= 10)
);

create table app.place_hours (
  id bigint generated always as identity,
  place_id bigint not null,
  weekday smallint not null,
  opens_at time,
  closes_at time,
  closes_next_day boolean not null default false,
  is_day_off boolean not null default false,
  memo text,
  created_by uuid,
  updated_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint place_hours_pkey primary key (id),
  constraint place_hours_memo_check check (char_length(memo) <= 200),
  constraint place_hours_weekday_check check (weekday between 1 and 7),
  constraint place_hours_time_check check ((is_day_off and opens_at is null and closes_at is null) or (not is_day_off and opens_at is not null and closes_at is not null and (closes_next_day or closes_at > opens_at)))
);

create table app.place_links (
  id bigint generated always as identity,
  place_id bigint not null,
  kind text not null,
  service text not null,
  external_id text,
  url text not null,
  created_by uuid,
  updated_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint place_links_pkey primary key (id),
  constraint place_links_kind_check check (kind in ('map', 'booking', 'delivery', 'official', 'sns')),
  constraint place_links_service_check check (service in ('kakao_map', 'naver_map', 'google_maps', 'naver_booking', 'catchtable', 'baemin', 'coupangeats', 'website', 'instagram')),
  constraint place_links_external_id_check check (char_length(external_id) <= 60),
  constraint place_links_url_check check (char_length(url) between 1 and 500)
);

create table app.place_license_candidates (
  id bigint generated always as identity,
  place_id bigint not null,
  mgmt_no text not null,
  match_reason text,
  status text not null default 'pending',
  decided_by uuid,
  decided_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint place_license_candidates_pkey primary key (id),
  constraint place_license_candidates_mgmt_no_check check (char_length(mgmt_no) between 1 and 40),
  constraint place_license_candidates_match_reason_check check (char_length(match_reason) <= 50),
  constraint place_license_candidates_status_check check (status in ('pending', 'linked', 'rejected'))
);

create table app.place_status_events (
  id bigint generated always as identity,
  place_id bigint not null,
  status text not null,
  source text not null,
  observed_on date not null,
  evidence text,
  inquiry_id bigint,
  sync_run_id bigint,
  created_by uuid,
  created_at timestamptz not null default now(),
  constraint place_status_events_pkey primary key (id),
  constraint place_status_events_status_check check (status in ('open', 'closed', 'unknown')),
  constraint place_status_events_source_check check (source in ('license', 'submission', 'admin')),
  constraint place_status_events_evidence_check check (char_length(evidence) <= 300)
);

-- 외래 키
alter table app.places add constraint places_created_by_fkey foreign key (created_by) references app.users (id);
alter table app.places add constraint places_updated_by_fkey foreign key (updated_by) references app.users (id);
alter table app.place_names add constraint place_names_created_by_fkey foreign key (created_by) references app.users (id);
alter table app.place_names add constraint place_names_updated_by_fkey foreign key (updated_by) references app.users (id);
alter table app.place_hours add constraint place_hours_created_by_fkey foreign key (created_by) references app.users (id);
alter table app.place_hours add constraint place_hours_updated_by_fkey foreign key (updated_by) references app.users (id);
alter table app.place_links add constraint place_links_created_by_fkey foreign key (created_by) references app.users (id);
alter table app.place_links add constraint place_links_updated_by_fkey foreign key (updated_by) references app.users (id);
alter table app.places add constraint places_license_mgmt_no_fkey
  foreign key (license_mgmt_no) references app.license_places (mgmt_no);
alter table app.place_names add constraint place_names_place_id_fkey
  foreign key (place_id) references app.places (id) on delete cascade;
alter table app.place_hours add constraint place_hours_place_id_fkey
  foreign key (place_id) references app.places (id) on delete cascade;
alter table app.place_links add constraint place_links_place_id_fkey
  foreign key (place_id) references app.places (id) on delete cascade;
alter table app.place_license_candidates add constraint place_license_candidates_place_id_fkey
  foreign key (place_id) references app.places (id) on delete cascade;
alter table app.place_license_candidates add constraint place_license_candidates_mgmt_no_fkey
  foreign key (mgmt_no) references app.license_places (mgmt_no);
alter table app.place_license_candidates add constraint place_license_candidates_decided_by_fkey
  foreign key (decided_by) references app.users (id);
alter table app.place_status_events add constraint place_status_events_place_id_fkey
  foreign key (place_id) references app.places (id);
alter table app.place_status_events add constraint place_status_events_created_by_fkey
  foreign key (created_by) references app.users (id);

-- 인덱스
create index places_country_code_admin_area_locality_idx on app.places (country_code, admin_area, locality);
create index places_status_idx on app.places (status);
create unique index place_names_place_id_kind_name_key on app.place_names (place_id, kind, name);
create index place_hours_place_id_weekday_idx on app.place_hours (place_id, weekday);
create unique index place_links_place_id_service_key on app.place_links (place_id, service);
create index license_places_is_open_idx on app.license_places (is_open);
create unique index place_license_candidates_place_id_mgmt_no_key on app.place_license_candidates (place_id, mgmt_no);
create index place_status_events_place_id_observed_on_id_idx on app.place_status_events (place_id, observed_on, id);
create unique index places_license_mgmt_no_key on app.places (license_mgmt_no) where deleted_at is null;
create index places_search_key_trgm_idx on app.places using gin (search_key gin_trgm_ops);
create index places_initials_key_trgm_idx on app.places using gin (initials_key gin_trgm_ops);
create index place_names_search_key_trgm_idx on app.place_names using gin (search_key gin_trgm_ops);
create index place_names_initials_key_trgm_idx on app.place_names using gin (initials_key gin_trgm_ops);
create index license_places_search_key_trgm_idx on app.license_places using gin (search_key gin_trgm_ops);
create index places_geom_idx on app.places using gist (geom);
create index license_places_geom_idx on app.license_places using gist (geom);

-- updated_at 트리거
create trigger license_places_set_updated_at before update on app.license_places
  for each row execute function app.set_updated_at();
create trigger places_set_updated_at before update on app.places
  for each row execute function app.set_updated_at();
create trigger place_names_set_updated_at before update on app.place_names
  for each row execute function app.set_updated_at();
create trigger place_hours_set_updated_at before update on app.place_hours
  for each row execute function app.set_updated_at();
create trigger place_links_set_updated_at before update on app.place_links
  for each row execute function app.set_updated_at();
create trigger place_license_candidates_set_updated_at before update on app.place_license_candidates
  for each row execute function app.set_updated_at();

-- 설명
comment on table app.places is '근거·리뷰·리스트가 붙는 우리 가게. 노출 제한은 place_restrictions. 전국 식당 점은 license_places에서 그린다. geom GiST, search_key GIN(pg_trgm). license_mgmt_no는 deleted_at IS NULL 부분 고유.';
comment on column app.places.public_id is '주소 /p/{public_id}/{slug}';
comment on column app.places.slug is '상호로 만든 주소용 이름. 바뀌어도 public_id로 찾음';
comment on column app.places.source is 'license(인허가) | manual(직접 등록)';
comment on column app.places.license_mgmt_no is '인허가 관리번호. 직접 등록은 비움';
comment on column app.places.name is '공식 상호(현지어). NFC';
comment on column app.places.search_key is '생성 열: 공백·기호 뺀 소문자 상호. GIN(pg_trgm)';
comment on column app.places.initials_key is '생성 열: app.hangul_initials(search_key와 같은 식). 생성 열끼리는 서로 참조할 수 없어 같은 식을 씀. 한글은 초성, 나머지 글자는 그대로. GIN(pg_trgm)';
comment on column app.places.country_code is 'ISO 3166-1 alpha-2';
comment on column app.places.admin_area is '시·도 / 해외 주·도';
comment on column app.places.locality is '시·군·구 / 해외 도시';
comment on column app.places.sigungu_code is '국내 시·군·구 코드 = 행정표준코드 법정동코드 앞 5자리';
comment on column app.places.address is '나라별 자유 형식';
comment on column app.places.geom is 'Point 4326';
comment on column app.places.business_type is '공통 코드 business_type';
comment on column app.places.food_group is '공통 코드 food_group';
comment on column app.places.status is 'place_status_events의 가장 최근 행으로 트리거가 맞춤. 직접 고치지 않음';
comment on column app.places.status_source is '트리거가 맞춤';
comment on column app.places.closed_on is '트리거가 맞춤';
comment on column app.places.verified_at is '마지막 확인(직접 등록 재확인)';
comment on column app.places.owner_changed_on is '업주가 바뀐 날. 이보다 앞선 근거에 "이전 운영자 때" 표시';
comment on table app.place_names is '검색은 places.name과 이 표를 함께 본다(GIN pg_trgm)';
comment on column app.place_names.search_key is '생성 열. GIN(pg_trgm)';
comment on column app.place_names.initials_key is '생성 열: app.hangul_initials(search_key와 같은 식). 생성 열끼리는 서로 참조할 수 없어 같은 식을 씀. 한글은 초성, 나머지 글자는 그대로. GIN(pg_trgm)';
comment on column app.place_names.kind is 'alias(간판·줄임말) | translation(번역 이름)';
comment on column app.place_names.lang is 'BCP 47. 번역 이름일 때';
comment on table app.place_hours is '가게 시간대(places.timezone) 기준';
comment on column app.place_hours.weekday is 'ISO 8601: 1=월 ~ 7=일(PostgreSQL isodow, Java DayOfWeek). 한 요일에 시간대 여러 개 가능';
comment on column app.place_hours.closes_next_day is '자정 넘어 닫음';
comment on column app.place_hours.memo is '브레이크 타임 등';
comment on column app.place_links.external_id is '카카오 장소 ID 등(링크용으로만 저장)';
comment on column app.place_links.url is 'https, 서비스별 도메인만';
comment on table app.license_places is '인허가 원본 사본(폐업 포함). 매일 동기화는 source_updated_at이 바뀐 행만 갱신. geom GiST, search_key GIN(pg_trgm). Phase 2부터 영업 중이고 좌표가 있는 행으로 지도용 PMTiles(회색 점)를 만듦';
comment on column app.license_places.mgmt_no is '인허가 관리번호';
comment on column app.license_places.service_code is 'general_restaurant(일반음식점) | rest_restaurant(휴게음식점) | bakery(제과점영업)';
comment on column app.license_places.search_key is '생성 열. GIN(pg_trgm). 초성 열은 두지 않음(관리자 매칭용이라 사용자 초성 검색 대상이 아님, 행이 많아 인덱스 비용이 큼)';
comment on column app.license_places.category_name is '업태구분명';
comment on column app.license_places.status_name is '원본 영업 상태 이름';
comment on column app.license_places.geom is 'EPSG:5174 → 4326';
comment on table app.place_license_candidates is '매일 동기화가 만든 연결 후보. 자동으로 합치지 않고 관리자가 확인';
comment on column app.place_license_candidates.place_id is '직접 등록 가게';
comment on table app.place_status_events is '가게 영업 상태의 이력(폐업·이전 판정의 근거). 쌓기만 하고 고치지 않음. places.status·status_source·closed_on은 이 표의 가장 최근 행(observed_on, id 순)으로 트리거가 맞춤';
comment on column app.place_status_events.source is 'license(인허가 동기화) | submission(제보 확인) | admin(운영자 확인)';
comment on column app.place_status_events.observed_on is '그 상태를 확인한 날(폐업이면 폐업일)';
comment on column app.place_status_events.evidence is '근거: 인허가 관리번호·변경일, 공식 SNS 주소, 문의 번호 등';
comment on column app.place_status_events.sync_run_id is '인허가 동기화가 만든 행이면 실행 기록';
comment on column app.place_status_events.created_by is '운영자가 확인한 행이면 운영자';
-- 영업 상태 이력은 쌓기만 한다
create trigger place_status_events_append_only before update or delete on app.place_status_events
  for each row execute function app.reject_change();

-- 가게 영업 상태(places.status·status_source·closed_on)는 이력의 가장 최근 행(observed_on, id 순)으로 맞춘다.
-- 원본은 place_status_events 하나이고, 같은 트랜잭션에서 맞춘다.
create function app.sync_place_status() returns trigger
language plpgsql as $$
begin
  update app.places p
     set status = e.status,
         status_source = e.source,
         closed_on = case when e.status = 'closed' then e.observed_on end
    from (select status, source, observed_on
            from app.place_status_events
           where place_id = new.place_id
           order by observed_on desc, id desc
           limit 1) e
   where p.id = new.place_id;
  return null;
end
$$;

create trigger place_status_events_sync after insert on app.place_status_events
  for each row execute function app.sync_place_status();
