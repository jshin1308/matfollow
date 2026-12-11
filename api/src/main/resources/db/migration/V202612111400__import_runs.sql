-- 엑셀(CSV) 일괄 등록의 진행 상태와 행별 결과(FR-ADMIN-13, 결정 기록 0030). 데이터베이스 설계서 점검 8번의 결정이다.
-- 진행 중(running)인데 10분 넘게 새 행을 끝내지 못하면 API가 멈춘 것(failed)으로 보인다(서버 재시작 등).

create table app.import_runs (
  id bigint generated always as identity,
  file_name text not null,
  status text not null default 'running',
  total_rows int not null,
  done_rows int not null default 0,
  failed_rows int not null default 0,
  created_by uuid not null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  finished_at timestamptz,
  constraint import_runs_pkey primary key (id),
  constraint import_runs_file_name_check check (char_length(file_name) between 1 and 200),
  constraint import_runs_status_check check (status in ('running', 'done', 'failed')),
  constraint import_runs_rows_check check (total_rows >= 0 and done_rows >= 0 and failed_rows >= 0),
  constraint import_runs_created_by_fkey foreign key (created_by) references app.users (id)
);

create table app.import_run_rows (
  run_id bigint not null,
  row_no int not null,
  status text not null,
  message text,
  media_public_id text,
  visit_id bigint,
  created_at timestamptz not null default now(),
  constraint import_run_rows_pkey primary key (run_id, row_no),
  constraint import_run_rows_run_id_fkey foreign key (run_id) references app.import_runs (id) on delete cascade,
  constraint import_run_rows_status_check check (status in ('created', 'skipped', 'failed')),
  constraint import_run_rows_message_check check (char_length(message) <= 300)
);

create trigger import_runs_set_updated_at before update on app.import_runs
  for each row execute function app.set_updated_at();

create index import_runs_created_at_idx on app.import_runs (created_at);

grant select, insert, update on app.import_runs to ${app_role};
grant select, insert on app.import_run_rows to ${app_role};
