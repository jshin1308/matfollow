-- 콘텐츠 입력 도구(개발 3단계)의 처음 값과 규칙(결정 기록 0029).

-- 1. 플랫폼: Phase 1은 YouTube 한 줄(데이터베이스 설계서 platforms). 링크 해석 규칙은 코드(content.VideoLinks)에 있다.
insert into app.platforms (code, name, category, home_url, terms_checked_on, sort_order)
values ('youtube', 'YouTube', 'video', 'https://www.youtube.com', date '2026-12-11', 10)
on conflict (code) do nothing;

-- 2. 제외 사유: 원 채널 영상 아님(POL-CONT-11, 백로그 IDEA-057). 출연자 본인 채널이나 방송사·제작사 공식 채널이 아닌 재업로드 영상은 근거로 쓰지 않는다.
insert into app.common_codes (group_code, code, sort_order)
values ('skip_reason', 'not_original', 80)
on conflict (group_code, code) do nothing;
insert into app.common_code_labels (group_code, code, lang, label)
values ('skip_reason', 'not_original', 'ko', '원 채널 영상 아님')
on conflict (group_code, code, lang) do nothing;

-- 3. 입력 대기열: 같은 영상은 대기·입력 중에 하나만 둔다(FR-ADMIN-04).
create unique index intake_queue_open_video_key on app.intake_queue (platform_code, external_id)
  where status in ('waiting', 'in_progress') and external_id is not null;
