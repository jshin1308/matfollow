-- 공통 코드 처음 값과 운영 설정 키의 값 형식(결정 기록 0016, 데이터베이스 설계서 8장·12장 제안 5, 백로그 IDEA-034).
-- 코드 값과 이름의 원본은 서비스 정책서다. 코드 값은 만든 뒤 바꾸지 않고, 쓰지 않게 되면 is_active만 끈다.

-- 1. 공통 코드 처음 값
--    업태(business_type)·음식 종류(food_group)·메뉴 크기(menu_size)는 넣지 않는다(결정 기록 0016).
insert into app.common_codes (group_code, code, sort_order) values
  -- 문의 유형(POL-INQ-02). Phase 2 유형(review_removal, review_manipulation, ranking_dispute)은 리뷰와 함께 더한다.
  ('inquiry_type', 'info_error', 10),
  ('inquiry_type', 'link_error', 20),
  ('inquiry_type', 'video_submission', 30),
  ('inquiry_type', 'exclusion_request', 40),
  ('inquiry_type', 'rights_holder', 50),
  ('inquiry_type', 'ad_inquiry', 60),
  ('inquiry_type', 'privacy_request', 70),
  ('inquiry_type', 'service_feedback', 80),
  -- 노출 조치 사유(POL-RESTRICT-03)
  ('restriction_reason', 'business_load', 10),
  ('restriction_reason', 'review_attack', 20),
  ('restriction_reason', 'closure', 30),
  ('restriction_reason', 'privacy', 40),
  ('restriction_reason', 'safety', 50),
  ('restriction_reason', 'legal', 60),
  ('restriction_reason', 'evidence_gone', 70),
  -- 근거 제외·해제 사유(POL-CONT-02)
  ('skip_reason', 'unidentifiable', 10),
  ('skip_reason', 'overseas', 20),
  ('skip_reason', 'conflict', 30),
  ('skip_reason', 'not_food', 40),
  ('skip_reason', 'duplicate', 50),
  ('skip_reason', 'wrong_link', 60),
  ('skip_reason', 'content_gone', 70);

insert into app.common_code_labels (group_code, code, lang, label) values
  ('inquiry_type', 'info_error', 'ko', '정보 오류'),
  ('inquiry_type', 'link_error', 'ko', '근거 연결 오류'),
  ('inquiry_type', 'video_submission', 'ko', '영상 제보'),
  ('inquiry_type', 'exclusion_request', 'ko', '노출 제외 요청'),
  ('inquiry_type', 'rights_holder', 'ko', '권리자 요청(출연자·소속사)'),
  ('inquiry_type', 'ad_inquiry', 'ko', '광고·유료 노출 문의'),
  ('inquiry_type', 'privacy_request', 'ko', '개인정보 요청'),
  ('inquiry_type', 'service_feedback', 'ko', '서비스 제보'),
  ('restriction_reason', 'business_load', 'ko', '손님 몰림으로 영업 부담'),
  ('restriction_reason', 'review_attack', 'ko', '리뷰 공격'),
  ('restriction_reason', 'closure', 'ko', '공사·장기 휴업'),
  ('restriction_reason', 'privacy', 'ko', '사생활 침해'),
  ('restriction_reason', 'safety', 'ko', '신변 안전'),
  ('restriction_reason', 'legal', 'ko', '법원·기관 결정'),
  ('restriction_reason', 'evidence_gone', 'ko', '근거 소멸'),
  ('skip_reason', 'unidentifiable', 'ko', '가게 특정 불가'),
  ('skip_reason', 'overseas', 'ko', '해외 가게'),
  ('skip_reason', 'conflict', 'ko', '이해관계'),
  ('skip_reason', 'not_food', 'ko', '음식점이 아님'),
  ('skip_reason', 'duplicate', 'ko', '같은 가게·영상 중복'),
  ('skip_reason', 'wrong_link', 'ko', '연결 오류'),
  ('skip_reason', 'content_gone', 'ko', '영상 삭제·비공개');

-- 2. 운영 설정 키의 값 형식
--    서버도 저장 전에 같은 형식을 검사한다(관리자 API). DB 검사는 마지막 방어선이고, 운영자가 DB에서 직접 고칠 때(runbook)도 지킨다.
--    정한 키만 검사하고 나머지 키는 통과시킨다. 정한 키의 값에 필드를 더하는 것은 허용한다(공개 API는 정한 필드만 내보낸다).

-- 이메일 주소 형식: WHATWG HTML 표준의 "valid e-mail address" 정규식, 길이는 RFC 5321의 경로 한도(254자).
create function app.is_email_address(p text) returns boolean
language sql immutable parallel safe strict as $$
  select char_length(p) <= 254
     and p ~ '^[a-zA-Z0-9.!#$%&''*+/=?^_`{|}~-]+@[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(?:\.[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)*$'
$$;

-- 날짜 형식: ISO 8601 달력 날짜(YYYY-MM-DD)이고 달력에 있는 날. make_date는 IMMUTABLE이고 없는 날이면 오류를 낸다.
create function app.is_iso_date(p text) returns boolean
language plpgsql immutable parallel safe strict as $$
begin
  if p !~ '^[0-9]{4}-[0-9]{2}-[0-9]{2}$' then
    return false;
  end if;
  perform make_date(substr(p, 1, 4)::int, substr(p, 6, 2)::int, substr(p, 9, 2)::int);
  return true;
exception
  when datetime_field_overflow or invalid_datetime_format then
    return false;
end
$$;

create function app.site_setting_value_is_valid(p_key text, p_value jsonb) returns boolean
language plpgsql immutable parallel safe as $$
declare
  v_year record;
  v_day jsonb;
begin
  case p_key
    -- 점검 모드(설계서 F-20): { "enabled": boolean, "message": null | 1~200자 }
    when 'maintenance' then
      return jsonb_typeof(p_value) = 'object'
         and jsonb_typeof(p_value -> 'enabled') = 'boolean'
         and coalesce(jsonb_typeof(p_value -> 'message'), 'null') in ('null', 'string')
         and (jsonb_typeof(p_value -> 'message') is distinct from 'string'
              or char_length(p_value ->> 'message') between 1 and 200);

    -- 운영 알림 받는 주소(UX 제안 P9, 공개하지 않음): { "recipients": [이메일, 최대 10개] }
    when 'operator_alert_emails' then
      if jsonb_typeof(p_value) <> 'object' or jsonb_typeof(p_value -> 'recipients') <> 'array'
         or jsonb_array_length(p_value -> 'recipients') > 10 then
        return false;
      end if;
      return not exists (
        select 1 from jsonb_array_elements(p_value -> 'recipients') as r(v)
         where jsonb_typeof(r.v) <> 'string' or not app.is_email_address(r.v #>> '{}'));

    -- 연도별 공휴일(POL-OPS-05, 「관공서의 공휴일에 관한 규정」): { "2027": [{ "date": "2027-01-01", "name": "1월 1일" }] }
    when 'holidays' then
      if jsonb_typeof(p_value) <> 'object' then
        return false;
      end if;
      for v_year in select key, value from jsonb_each(p_value) loop
        if v_year.key !~ '^[0-9]{4}$' or jsonb_typeof(v_year.value) <> 'array' then
          return false;
        end if;
        for v_day in select value from jsonb_array_elements(v_year.value) loop
          if jsonb_typeof(v_day) <> 'object'
             or jsonb_typeof(v_day -> 'date') is distinct from 'string'
             or not app.is_iso_date(v_day ->> 'date')
             or left(v_day ->> 'date', 4) <> v_year.key
             or jsonb_typeof(v_day -> 'name') is distinct from 'string'
             or char_length(v_day ->> 'name') not between 1 and 50 then
            return false;
          end if;
        end loop;
      end loop;
      return true;

    else
      return true;
  end case;
end
$$;

alter table app.site_settings
  add constraint site_settings_value_check check (app.site_setting_value_is_valid(key, value));

comment on column app.site_settings.value is 'JSON 값. 키별 형식은 site_setting_value_is_valid가 검사(maintenance, operator_alert_emails, holidays). 공개 API는 코드의 공개 허용 키(maintenance)만 내보냄';

-- 3. 운영 설정 기본값. 점검 모드는 꺼짐, 알림 주소와 공휴일은 운영자가 관리자 화면(또는 runbook의 SQL)으로 채운다.
--    공휴일은 한국천문연구원이 매년 6월께 내는 다음 해 월력요항(공휴일·대체공휴일)을 보고 넣는다.
insert into app.site_settings (key, value) values
  ('maintenance', '{"enabled": false, "message": null}'),
  ('operator_alert_emails', '{"recipients": []}'),
  ('holidays', '{}');
