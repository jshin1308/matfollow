package com.matfollow.operation;

import static com.matfollow.support.AdminApi.etag;
import static com.matfollow.support.AdminApi.read;
import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import com.matfollow.operation.application.Deadlines;
import com.matfollow.operation.mail.MailDispatcher;
import com.matfollow.support.AdminApi;
import com.matfollow.support.OperatorLogins;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** 제보·문의 접수(F-11), 개인정보 요청(F-12), 메일 발송함(F-13), 행동 로그(F-18), 운영자 문의 처리(API 명세서 9.5·9.6). */
@ApiTest
@Transactional
class InquiryApiTests {

  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

  @Autowired MockMvcTester mvc;
  @Autowired OperatorLogins logins;
  @Autowired JdbcTemplate jdbc;
  @Autowired Deadlines deadlines;
  @Autowired MailDispatcher dispatcher;

  AdminApi api;

  @BeforeEach
  void login() {
    api = AdminApi.owner(mvc, logins);
  }

  @Test
  void acceptsAnInquiryWithItsDueDateAndQueuesTheReceipt() {
    String place = place();
    String body = unique("영업시간이 바뀌었어요. 월요일은 쉽니다.");
    MvcTestResult result =
        submit(
            inquiry("info_error", body)
                .with("placeId", place)
                .with("replyEmail", "someone@example.com")
                .with("replyConsent", true));

    LocalDate today = LocalDate.now(SEOUL);
    LocalDate due = deadlines.businessDays(today, 3);
    assertThat(result).hasStatus(HttpStatus.ACCEPTED);
    assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("received");
    assertThat(result).bodyJson().extractingPath("$.dueOn").isEqualTo(due.toString());

    Map<String, Object> row = row(body);
    assertThat(row.get("status")).isEqualTo("new");
    assertThat(row.get("due_on").toString()).isEqualTo(due.toString());
    assertThat(row.get("consented_at")).isNotNull();
    assertThat(row.get("reply_email_purge_on").toString()).isEqualTo(today.plusDays(90).toString());
    assertThat(row.get("place_id")).isNotNull();
    assertThat(mails("someone@example.com", "inquiry_received")).hasSize(1);
  }

  @Test
  void placeTypesNeedAPlaceAndAnEmailNeedsConsent() {
    MvcTestResult noPlace = submit(inquiry("link_error", unique("근거가 다른 가게예요")));
    assertThat(noPlace).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(noPlace).bodyJson().extractingPath("$.errors[0].field").isEqualTo("placeId");

    MvcTestResult unknownPlace =
        submit(inquiry("link_error", unique("근거가 다른 가게예요")).with("placeId", "zzzzzzzzzz"));
    assertThat(unknownPlace).hasStatus(HttpStatus.BAD_REQUEST);

    MvcTestResult noConsent =
        submit(
            inquiry("service_feedback", unique("좋아요"))
                .with("replyEmail", "a@example.com")
                .with("replyConsent", false));
    assertThat(noConsent).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(noConsent).bodyJson().extractingPath("$.errors[0].field").isEqualTo("replyConsent");

    MvcTestResult unknownType = submit(inquiry("review_removal", unique("리뷰 지워 주세요")));
    assertThat(unknownType).bodyJson().extractingPath("$.errors[0].field").isEqualTo("typeCode");

    MvcTestResult httpLink =
        submit(inquiry("service_feedback", unique("링크")).with("linkUrl", "http://example.com"));
    assertThat(httpLink).hasStatus(HttpStatus.BAD_REQUEST);
  }

  @Test
  void botsGetTheSameAnswerButNothingIsStored() {
    String honeypot = unique("광고");
    assertThat(submit(inquiry("service_feedback", honeypot).with("website", "https://spam")))
        .hasStatus(HttpStatus.ACCEPTED);
    String fast = unique("빠름");
    assertThat(submit(inquiry("service_feedback", fast).with("elapsedMs", 500)))
        .hasStatus(HttpStatus.ACCEPTED);

    assertThat(count(honeypot) + count(fast)).isZero();
  }

  @Test
  void spamIsKeptAsRejectedWithoutMail() {
    jdbc.update("insert into app.blocked_terms (kind, term) values ('spam', '카지노사이트')");
    String body = unique("최고의 카지노 사이트 바로가기");
    assertThat(
            submit(
                inquiry("service_feedback", body)
                    .with("replyEmail", "spam@example.com")
                    .with("replyConsent", true)))
        .hasStatus(HttpStatus.ACCEPTED);

    Map<String, Object> row = row(body);
    assertThat(row.get("status")).isEqualTo("rejected");
    assertThat(row.get("admin_memo")).isEqualTo("스팸 단어");
    assertThat(row.get("closed_at")).isNotNull();
    assertThat(mails("spam@example.com", null)).isEmpty();
  }

  @Test
  void rightsHolderRequestsAlertOperatorsRightAway() {
    jdbc.update(
        "update app.site_settings set value = '{\"recipients\": [\"ops@example.com\"]}'"
            + " where key = 'operator_alert_emails'");
    submit(inquiry("rights_holder", unique("출연자 소속사입니다")));

    List<Map<String, Object>> alerts = mails("ops@example.com", "operator_alert");
    assertThat(alerts).hasSize(1);
    assertThat(alerts.getFirst().get("payload").toString()).contains("권리자 요청");
  }

  @Test
  void privacyRequestsAreVerifiedByTheMailedLinkBeforeTheyCanBeDone() {
    String email = "me+" + UUID.randomUUID() + "@example.com";
    String body = unique("제 문의 기록을 지워 주세요");
    MvcTestResult missingKind =
        submit(
            inquiry("privacy_request", body).with("replyEmail", email).with("replyConsent", true));
    assertThat(missingKind).bodyJson().extractingPath("$.errors[0].field").isEqualTo("privacyKind");

    MvcTestResult accepted =
        submit(
            inquiry("privacy_request", body)
                .with("replyEmail", email)
                .with("replyConsent", true)
                .with("privacyKind", "deletion"));
    assertThat(accepted)
        .bodyJson()
        .extractingPath("$.dueOn")
        .isEqualTo(deadlines.calendarDays(LocalDate.now(SEOUL), 10).toString());
    long id = ((Number) row(body).get("id")).longValue();
    // 같은 주소로 남은 다른 문의와 보내지 않은 메일도 삭제 대상이다.
    String other = unique("예전 문의");
    submit(inquiry("service_feedback", other).with("replyEmail", email).with("replyConsent", true));

    String verifyPayload = mails(email, "privacy_verify").getFirst().get("payload").toString();
    String token =
        URLDecoder.decode(
            verifyPayload.replaceAll("(?s).*token=([^\"]+)\".*", "$1"), StandardCharsets.UTF_8);

    String uri = "/api/v1/admin/inquiries/" + id;
    MvcTestResult early = api.patch(uri, Map.of("status", "done"), etag(api.get(uri)));
    assertThat(early).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
    assertThat(early).bodyJson().extractingPath("$.code").isEqualTo("PRIVACY_NOT_VERIFIED");

    assertThat(postPublic("/api/v1/privacy-verifications", Map.of("token", token + "x")))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("VERIFICATION_TOKEN_INVALID");
    assertThat(postPublic("/api/v1/privacy-verifications", Map.of("token", token)))
        .hasStatus(HttpStatus.NO_CONTENT);

    MvcTestResult fetched = api.get(uri);
    assertThat(fetched).bodyJson().extractingPath("$.replyEmail").asString().startsWith("m***@");
    assertThat(fetched).bodyJson().extractingPath("$.verifiedAt").isNotNull();
    // 화면은 본문의 etag를 If-Match로 보낸다. 헤더와 같아야 한다.
    assertThat(fetched).bodyJson().extractingPath("$.etag").isEqualTo(etag(fetched));

    MvcTestResult done = api.patch(uri, Map.of("status", "done"), etag(fetched));
    assertThat(done).hasStatusOk();
    assertThat(done).bodyJson().extractingPath("$.replyEmail").isNull();
    assertThat(row(other).get("reply_email")).isNull();
    assertThat(mails(email, "inquiry_received")).isEmpty();
  }

  @Test
  void operatorsSeeMaskedEmailsAndRevealOrExportWithAReason() {
    String email = "reader+" + UUID.randomUUID() + "@example.com";
    String body = unique("제 기록을 보여 주세요");
    submit(
        inquiry("privacy_request", body)
            .with("replyEmail", email)
            .with("replyConsent", true)
            .with("privacyKind", "access"));
    long id = ((Number) row(body).get("id")).longValue();

    MvcTestResult list = api.get("/api/v1/admin/inquiries?typeCode=privacy_request");
    assertThat(list).hasStatusOk();
    assertThat(list)
        .bodyJson()
        .extractingPath("$.items[0].replyEmail")
        .asString()
        .startsWith("r***@");

    MvcTestResult notVerified =
        api.post("/api/v1/admin/inquiries/" + id + ":export", Map.of("reason", "열람 요청 처리"));
    assertThat(notVerified).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);

    MvcTestResult revealed =
        api.post("/api/v1/admin/inquiries/" + id + ":reveal-email", Map.of("reason", "회신 확인"));
    assertThat(revealed).bodyJson().extractingPath("$.replyEmail").isEqualTo(email);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from app.admin_audit_logs where action = 'view'"
                    + " and target_table = 'inquiries' and target_id = ? and reason = '회신 확인'",
                Integer.class,
                Long.toString(id)))
        .isEqualTo(1);

    jdbc.update("update app.inquiries set verified_at = now() where id = ?", id);
    MvcTestResult exported =
        api.post("/api/v1/admin/inquiries/" + id + ":export", Map.of("reason", "열람 요청 처리"));
    assertThat(exported).hasStatusOk();
    assertThat(exported).bodyJson().extractingPath("$.inquiries[0].replyEmail").isEqualTo(email);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from app.admin_audit_logs where action = 'export' and target_id = ?",
                Integer.class,
                Long.toString(id)))
        .isEqualTo(1);

    assertThat(
            api.post(
                "/api/v1/admin/inquiries/" + id + ":reply", Map.of("body", "요청하신 기록을 보내 드려요.")))
        .hasStatus(HttpStatus.ACCEPTED);
    assertThat(mails(email, "inquiry_reply")).hasSize(1);
  }

  @Test
  void closingSetsTheEmailPurgeDateAndReopeningRestoresIt() {
    String body = unique("서비스 좋아요");
    submit(
        inquiry("service_feedback", body)
            .with("replyEmail", "fan@example.com")
            .with("replyConsent", true));
    long id = ((Number) row(body).get("id")).longValue();
    String uri = "/api/v1/admin/inquiries/" + id;

    MvcTestResult stale = api.patch(uri, Map.of("status", "done"), "\"stale\"");
    assertThat(stale).hasStatus(HttpStatus.PRECONDITION_FAILED);

    MvcTestResult done =
        api.patch(uri, Map.of("status", "done", "adminMemo", "감사 회신"), etag(api.get(uri)));
    assertThat(done).hasStatusOk();
    assertThat(row(body).get("reply_email_purge_on").toString())
        .isEqualTo(LocalDate.now(SEOUL).plusDays(5).toString());
    assertThat(row(body).get("closed_at")).isNotNull();

    MvcTestResult reopened = api.patch(uri, Map.of("status", "in_progress"), etag(done));
    assertThat(reopened).bodyJson().extractingPath("$.adminMemo").isEqualTo("감사 회신");
    assertThat(row(body).get("closed_at")).isNull();
  }

  @Test
  void videoSubmissionsGoToTheIntakeQueue() {
    String url = "https://www.youtube.com/watch?v=" + videoId();
    String body = unique("이 영상도 넣어 주세요");
    submit(inquiry("video_submission", body).with("linkUrl", url));
    long id = ((Number) row(body).get("id")).longValue();

    MvcTestResult sent = api.post("/api/v1/admin/inquiries/" + id + ":to-intake", null);
    assertThat(sent).hasStatusOk();
    long item = ((Number) read(sent, "$.intakeItemId")).longValue();
    assertThat(
            jdbc.queryForObject(
                "select inquiry_id from app.intake_queue where id = ?", Long.class, item))
        .isEqualTo(id);
    assertThat(api.post("/api/v1/admin/inquiries/" + id + ":to-intake", null))
        .hasStatus(HttpStatus.CONFLICT);
  }

  @Test
  void dispatcherSendsQueuedMailAndOperatorsRetryFailures() {
    String to = "dispatch+" + UUID.randomUUID() + "@example.com";
    jdbc.update(
        "insert into app.mail_outbox (template, to_email, payload, next_attempt_at)"
            + " values ('inquiry_reply', ?, '{\"typeLabel\":\"서비스 제보\",\"reply\":\"고마워요\"}', now())",
        to);
    jdbc.update(
        "insert into app.mail_outbox (template, to_email, payload, next_attempt_at)"
            + " values ('no_such_template', ?, '{}', now())",
        to);
    dispatcher.dispatch();

    assertThat(mails(to, "inquiry_reply").getFirst().get("status")).isEqualTo("sent");
    Map<String, Object> broken = mails(to, "no_such_template").getFirst();
    assertThat(broken.get("status")).isEqualTo("queued");
    assertThat(((Number) broken.get("attempts")).intValue()).isEqualTo(1);
    assertThat(broken.get("last_error").toString()).doesNotContain(to);

    long id = ((Number) broken.get("id")).longValue();
    assertThat(api.post("/api/v1/admin/mail-outbox/" + id + ":retry", null))
        .hasStatus(HttpStatus.CONFLICT);
    jdbc.update("update app.mail_outbox set status = 'failed' where id = ?", id);
    MvcTestResult retried = api.post("/api/v1/admin/mail-outbox/" + id + ":retry", null);
    assertThat(retried).hasStatusOk();
    assertThat(retried).bodyJson().extractingPath("$.status").isEqualTo("queued");
    assertThat(retried).bodyJson().extractingPath("$.toEmail").asString().startsWith("d***@");

    MvcTestResult listed = api.get("/api/v1/admin/mail-outbox?status=queued");
    assertThat(listed).hasStatusOk();
  }

  @Test
  void eventsAcceptPlainTextBeaconsAndKeepOnlyAllowedValues() {
    UUID anon = UUID.randomUUID();
    String place = place();
    String now = java.time.Instant.now().toString();
    Map<String, Object> batch =
        Map.of(
            "anonId",
            anon.toString(),
            "device",
            "mobile",
            "events",
            List.of(
                Map.of(
                    "type",
                    "directions_click",
                    "occurredAt",
                    now,
                    "placeId",
                    place,
                    "entry",
                    "share",
                    "props",
                    Map.of("app", "kakao_map", "lat", 37.5, "email", "x@example.com")),
                Map.of(
                    "type",
                    "search",
                    "occurredAt",
                    now,
                    "props",
                    Map.of("query", "010-12345678 냉면", "resultCount", 0)),
                Map.of("type", "secret_type", "occurredAt", now)));
    MvcTestResult result =
        mvc.post()
            .uri("/api/v1/events")
            .header("Origin", OperatorLogins.PASSKEY_ORIGIN)
            .contentType(MediaType.TEXT_PLAIN)
            .content(JSON.writeValueAsString(batch))
            .exchange();
    assertThat(result).hasStatus(HttpStatus.NO_CONTENT);

    List<Map<String, Object>> rows =
        jdbc.queryForList(
            "select event_type, place_id, entry, props::text as props from app.event_logs"
                + " where anon_id = ? order by event_type",
            anon);
    assertThat(rows).hasSize(2);
    assertThat(rows.get(0).get("event_type")).isEqualTo("directions_click");
    assertThat(rows.get(0).get("place_id")).isNotNull();
    assertThat(rows.get(0).get("entry")).isEqualTo("share");
    assertThat(rows.get(0).get("props").toString()).isEqualTo("{\"app\": \"kakao_map\"}");
    assertThat(rows.get(1).get("props").toString()).contains("010-******** 냉면");

    Map<String, Object> tooMany =
        Map.of(
            "events",
            java.util.Collections.nCopies(21, Map.of("type", "page_view", "occurredAt", now)));
    assertThat(postPublic("/api/v1/events", tooMany)).hasStatus(HttpStatus.BAD_REQUEST);

    MvcTestResult crossSite =
        mvc.post()
            .uri("/api/v1/events")
            .header("Origin", "https://evil.example")
            .contentType(MediaType.TEXT_PLAIN)
            .content(JSON.writeValueAsString(batch))
            .exchange();
    assertThat(crossSite).hasStatus(HttpStatus.FORBIDDEN);
  }

  @Test
  void clientErrorsAreAccepted() {
    assertThat(
            postPublic(
                "/api/v1/client-errors",
                Map.of("message", "x is undefined (me@example.com)", "path", "/p/abc?q=1")))
        .hasStatus(HttpStatus.NO_CONTENT);
  }

  // ---- 도우미 ----

  /** 시험마다 겹치지 않는 본문(행을 본문으로 찾는다). */
  private static String unique(String text) {
    return text + " #" + UUID.randomUUID();
  }

  private static Body inquiry(String type, String body) {
    Body map = new Body();
    map.put("typeCode", type);
    map.put("requesterType", "visitor");
    map.put("body", body);
    map.put("website", "");
    map.put("elapsedMs", 8200);
    return map;
  }

  /** 요청 본문(Map에 값을 이어 붙인다). */
  static final class Body extends HashMap<String, Object> {
    Body with(String key, Object value) {
      put(key, value);
      return this;
    }
  }

  private MvcTestResult submit(Map<String, Object> body) {
    return postPublic("/api/v1/inquiries", body);
  }

  private MvcTestResult postPublic(String uri, Object body) {
    return mvc.post()
        .uri(uri)
        .header("Origin", OperatorLogins.PASSKEY_ORIGIN)
        .contentType(MediaType.APPLICATION_JSON)
        .content(JSON.writeValueAsString(body))
        .exchange();
  }

  private Map<String, Object> row(String body) {
    return jdbc.queryForMap("select * from app.inquiries where body = ?", body);
  }

  private int count(String body) {
    return jdbc.queryForObject(
        "select count(*) from app.inquiries where body = ?", Integer.class, body);
  }

  private List<Map<String, Object>> mails(String to, @Nullable String template) {
    return jdbc.queryForList(
        "select id, template, status, attempts, last_error, payload::text as payload"
            + " from app.mail_outbox where to_email = ? and (?::text is null or template = ?)"
            + " order by id",
        to,
        template,
        template);
  }

  private String place() {
    MvcTestResult created =
        api.post(
            "/api/v1/admin/places",
            Map.of(
                "manual",
                Map.of(
                    "name",
                    "문의 시험 가게 " + UUID.randomUUID().toString().substring(0, 8),
                    "address",
                    "서울특별시 중구 을지로 " + ThreadLocalRandom.current().nextInt(1, 999),
                    "location",
                    Map.of(
                        "longitude",
                        126.98 + ThreadLocalRandom.current().nextDouble(0.01),
                        "latitude",
                        37.56),
                    "confirmedNotInLicense",
                    true)));
    assertThat(created).hasStatus(HttpStatus.CREATED);
    return read(created, "$.publicId");
  }

  private static String videoId() {
    String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_-";
    var random = ThreadLocalRandom.current();
    var id = new StringBuilder();
    for (int i = 0; i < 11; i++) {
      id.append(alphabet.charAt(random.nextInt(alphabet.length())));
    }
    return id.toString();
  }
}
