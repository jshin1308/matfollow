-- 인허가 동기화·정기 작업 알림·매일 요약 메일(결정 기록 0035, 설계 문서 F-05).

-- 1. 정기 작업 기록은 작업별 최근 순으로 읽는다(대시보드·정기 작업 화면).
create index sync_runs_job_started_at_idx on app.sync_runs (job, started_at desc);

-- 2. 메일 템플릿 1판
insert into app.message_templates (code, version, subject, body, published_at) values
  ('job_failed', 1, '[맛팔로우 운영] 정기 작업이 실패했어요({{job}})',
   E'정기 작업 {{job}}이(가) {{startedAt}}에 시작해 실패했어요.\n오류: {{error}}\n\n관리자 화면의 정기 작업에서 다시 실행해 주세요. 그날 안에 다시 성공시켜야 해요(NFR-OPS-02).', now()),
  ('daily_summary', 1, '[맛팔로우 운영] 오늘 할 일({{date}})',
   E'{{date}} 오늘 할 일이에요.\n\n입력 대기열: {{intakeWaiting}}건\n기한 넘긴 문의: {{overdueInquiries}}건\n기한 넘긴 개인정보 요청: {{overduePrivacy}}건\n폐업 후보(확인 전): {{closureCandidates}}곳\n인허가 연결 후보: {{licenseCandidates}}건\n다시 확인할 가게(180일): {{staleVerifications}}곳\n링크 점검 실패: {{brokenLinks}}건\n실패한 정기 작업: {{failedJobs}}개\n실패한 메일: {{failedMails}}통\n\n관리자 화면 첫 화면에서 자세히 볼 수 있어요.', now());
