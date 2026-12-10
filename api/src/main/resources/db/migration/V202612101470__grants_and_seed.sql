-- 8. 실행 역할 권한과 기본 데이터

-- 실행 역할은 앱 표의 행만 다룬다. 쌓기만 하는 표는 읽기·넣기만 준다(결정 기록 0008).
grant select, insert, update, delete on
  app.common_codes,
  app.common_code_labels,
  app.site_settings,
  app.site_documents,
  app.message_templates,
  app.blocked_terms,
  app.users,
  app.user_identities,
  app.roles,
  app.role_permissions,
  app.admins,
  app.license_places,
  app.places,
  app.place_names,
  app.place_hours,
  app.place_links,
  app.place_license_candidates,
  app.platforms,
  app.people,
  app.channels,
  app.programs,
  app.program_hosts,
  app.media_items,
  app.media_people,
  app.visits,
  app.visit_menus,
  app.intake_queue,
  app.inquiries,
  app.owner_verifications,
  app.place_restrictions,
  app.mail_outbox,
  app.sync_runs,
  app.event_logs
  to ${app_role};

grant select, insert on app.admin_audit_logs, app.place_status_events to ${app_role};

-- 로그인 공식 표(auth 스키마)
grant usage on schema auth to ${app_role};
grant select, insert, update, delete on
  auth.spring_session,
  auth.spring_session_attributes,
  auth.user_entities,
  auth.user_credentials
  to ${app_role};

-- 기본 역할. 권한 목록은 코드에 두고 소유자는 코드에서 모든 권한을 가진다(설계 문서 관리자 화면 장).
-- 운영자 역할의 권한 연결(role_permissions)은 운영 API와 권한 이름이 생기는 M4에서 넣는다.
insert into app.roles (code, name, description, is_system) values
  ('owner', '소유자', '모든 권한. 지우거나 권한을 뺄 수 없다', true),
  ('operator', '운영자', '콘텐츠 입력과 문의 처리', true);
