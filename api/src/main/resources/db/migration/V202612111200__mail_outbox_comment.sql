-- 메일 발송을 Mailgun에서 Amazon SES로 바꾼 결정(0005)에 맞춰 표 설명만 고친다. 표 구조는 그대로다.
comment on table app.mail_outbox is '보낼 메일 목록(트랜잭션 아웃박스). 요청은 같은 트랜잭션에서 이 표에 쓰기만 하고, 예약 작업이 Amazon SES로 보내며 실패하면 늘어나는 간격으로 다시 시도. SES가 멈춰도 문의 접수는 실패하지 않음';
