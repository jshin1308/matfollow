-- 오픈 전 빈틈 고치기(결정 기록 0015). 적용한 마이그레이션은 고치지 않고 이 파일에서 바꾼다.

-- 1. 행동 로그: 서버 메모리에 모았다가 나중에 넣지 않는다(설계 "용량과 복원력 기준", 데이터베이스 설계서 12장 제안 1).
--    요청 기준 과금의 Cloud Run은 응답 뒤 CPU를 주지 않아 메모리 버퍼가 사라질 수 있다.
comment on table app.event_logs is '행동 로그. Phase 1은 파티션 없는 표, 행이 1천만 건을 넘거나 삭제가 느려지면 occurred_at 월별 파티션으로 바꿈(기본 키에 occurred_at을 미리 넣어 둠). 원본 14개월 보관 뒤 삭제, 지우기 전 event_monthly_stats에 월별 집계(2026-12-10 사용자 결정). 화면이 모아 보낸 묶음을 API가 그 요청 안에서 한 번에 넣는다(서버 메모리에 모았다가 나중에 넣지 않음). 쌓기만 하는 표라 외래 키 없이 번호만 둔다';

-- 2. 가게 마지막 확인일: 모든 가게에 보이고 검색엔진 구조화 데이터와 재확인 주기에 쓴다(UX 제안 P2).
comment on column app.places.verified_at is '마지막 확인일. 모든 가게에 보이고 JSON-LD dateModified와 180일 재확인 기준에 씀(인허가 대조·직접 등록 재확인·운영자 확인 때 갱신)';

-- 3. 메일 받는 주소는 보낸 뒤 5일 안에 지운다(POL-PRIV-04, 표준 개인정보 보호지침 5일, 백로그 IDEA-050).
comment on column app.mail_outbox.to_email is '받는 주소. 보낸 뒤 5일이 지나면 지움(purge_after, POL-PRIV-04)';

-- 4. 관리자 접속기록: 고칠 수 없고, 보관 기간(3년)이 지난 행만 지울 수 있다(POL-AUTH-04·POL-PRIV-10, 12장 제안 3).
--    개인정보 보호법 제21조는 보관 기간이 지나면 지체 없이 파기하라고 하므로 파기할 길이 있어야 한다.
--    트리거를 잠시 끄는 절차 대신 DB가 "3년 지난 행만"을 직접 지킨다. 실제 삭제는 정리 Job의 역할에만 권한을 준다(M6).
create function app.admin_audit_logs_guard() returns trigger
language plpgsql as $$
begin
  if tg_op = 'DELETE' and old.occurred_at < now() - interval '3 years' then
    return old;
  end if;
  raise exception 'admin_audit_logs is append-only (only rows older than 3 years can be deleted)'
    using errcode = 'restrict_violation';
end
$$;

drop trigger admin_audit_logs_append_only on app.admin_audit_logs;
create trigger admin_audit_logs_append_only before update or delete on app.admin_audit_logs
  for each row execute function app.admin_audit_logs_guard();

comment on table app.admin_audit_logs is '관리자 접속기록(개인정보의 안전성 확보조치 기준). 쌓기만 하고 고치지 않음(트리거가 UPDATE를 거부). 3년 보관(POL-AUTH-04·POL-PRIV-10) 뒤 파기: 트리거는 occurred_at이 3년 지난 행의 DELETE만 허용. 매일 보존 잠금 버킷에 별도 백업';

-- 5. 문의: 회신 이메일 수집 동의 시각과 처리 완료 시각(12장 제안 10, IDEA-035).
--    동의: 개인정보 보호법 제15조 제1항 제1호(정보주체의 동의), 동의를 받은 사실을 증명할 수 있어야 함.
--    완료 시각: 처리 완료일부터 5일 안 파기(POL-PRIV-04)의 기준. updated_at은 메모 수정에도 바뀌어 기준이 될 수 없다.
alter table app.inquiries
  add column consented_at timestamptz,
  add column closed_at timestamptz,
  add constraint inquiries_reply_email_consent_check check (reply_email is null or consented_at is not null),
  add constraint inquiries_closed_at_check check ((status in ('done', 'rejected')) = (closed_at is not null));

comment on column app.inquiries.consented_at is '회신 이메일 수집·이용 동의 시각(개인정보 보호법 제15조). 회신 이메일이 있으면 필수';
comment on column app.inquiries.closed_at is '처리 완료·반려 시각. 정리 작업이 이 시각부터 5일 안에 개인 식별 칸을 비움(POL-PRIV-04). 다시 열면 비움';

-- 6. 출연자 페이지 노출 상태(POL-NAME-07, UX 제안 P11). 권리자 요청은 확인 즉시 검색에서 빼거나(noindex) 내린다(hidden).
alter table app.people
  add column visibility text not null default 'public',
  add constraint people_visibility_check check (visibility in ('public', 'noindex', 'hidden'));

comment on column app.people.visibility is 'public(공개) | noindex(페이지는 두고 검색엔진에서 뺌, robots noindex) | hidden(페이지를 내림, 공개 API에서 404). 가게 페이지의 근거 문장은 사실 서술이라 남김(POL-NAME-07)';

-- 7. 가게마다 지금 유효한 노출 조치를 찾는 인덱스(12장 제안 6). 공개 페이지마다 묻는 질의:
--    place_id = ? and starts_at <= now() and (ends_at is null or ends_at > now())
--    now()는 IMMUTABLE이 아니어서 부분 인덱스 조건에 쓸 수 없으므로 (place_id, ends_at) 복합 인덱스로 찾는다.
create index place_restrictions_place_id_ends_at_idx on app.place_restrictions (place_id, ends_at);
