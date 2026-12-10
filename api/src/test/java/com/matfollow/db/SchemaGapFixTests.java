package com.matfollow.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 오픈 전 빈틈 고치기의 스키마 변경(결정 기록 0015, 데이터베이스 설계서 12장). */
class SchemaGapFixTests extends DbTestSupport {

  String comment(String table, String column) {
    String sql =
        (column == null)
            ? "select obj_description(to_regclass('app.' || ?), 'pg_class')"
            : "select col_description(to_regclass('app.' || ?),"
                + " (select attnum from pg_attribute where attrelid = to_regclass('app.' || ?)"
                + " and attname = ?))";
    return (column == null)
        ? jdbc.queryForObject(sql, String.class, table)
        : jdbc.queryForObject(sql, String.class, table, table, column);
  }

  // 12장 제안 1: 행동 로그는 서버 메모리에 모으지 않는다
  @Test
  void eventLogsCommentNoLongerDescribesServerMemoryBuffering() {
    assertThat(comment("event_logs", null)).doesNotContain("메모리 버퍼").contains("그 요청 안에서");
  }

  // UX 제안 P2: 마지막 확인일은 모든 가게에 쓴다
  @Test
  void placesVerifiedAtIsTheLastCheckedDateOfEveryPlace() {
    assertThat(comment("places", "verified_at")).contains("모든 가게").contains("dateModified");
  }

  // 백로그 IDEA-050: 메일 받는 주소는 5일 뒤 지운다(POL-PRIV-04)
  @Test
  void mailOutboxCommentFollowsFiveDayRetention() {
    assertThat(comment("mail_outbox", "to_email")).contains("5일").doesNotContain("7일");
  }

  // 12장 제안 3: 감사 로그는 고칠 수 없고, 3년이 지난 행만 지울 수 있다
  UUID auditAdmin() {
    UUID userId = user("u000000001");
    admin(userId, "owner");
    return userId;
  }

  void auditLog(UUID adminId, String occurredAt) {
    jdbc.update(
        "insert into app.admin_audit_logs (occurred_at, admin_id, action, target_table, target_id,"
            + " client_ip) values (?::timestamptz, ?, 'edit', 'places', 'p000000001', '203.0.113.1')",
        occurredAt,
        adminId);
  }

  @Test
  void auditLogsOlderThanThreeYearsCanBePurged() {
    UUID adminId = auditAdmin();
    auditLog(adminId, "2020-01-01T00:00:00Z");

    int deleted =
        jdbc.update(
            "delete from app.admin_audit_logs where occurred_at < now() - interval '3 years'");

    assertThat(deleted).isEqualTo(1);
  }

  @Test
  void auditLogsWithinThreeYearsCannotBeDeleted() {
    UUID adminId = auditAdmin();
    auditLog(adminId, "2026-01-01T00:00:00Z");

    assertSqlState(RESTRICT_VIOLATION, () -> jdbc.update("delete from app.admin_audit_logs"));
  }

  @Test
  void oldAuditLogsStillCannotBeChanged() {
    UUID adminId = auditAdmin();
    auditLog(adminId, "2020-01-01T00:00:00Z");

    assertSqlState(
        RESTRICT_VIOLATION, () -> jdbc.update("update app.admin_audit_logs set action = 'grant'"));
  }

  // 12장 제안 10, IDEA-035: 문의의 동의 시각과 처리 완료 시각
  long inquiry(String extraColumns, String extraValues) {
    return jdbc.queryForObject(
        "insert into app.inquiries (requester_type, type_code, body"
            + extraColumns
            + ") values ('visitor', 'info_error', '영업시간이 달라요'"
            + extraValues
            + ") returning id",
        Long.class);
  }

  @Test
  void replyEmailNeedsConsent() {
    assertViolates(
        "inquiries_reply_email_consent_check",
        () -> inquiry(", reply_email", ", 'me@example.com'"));
  }

  @Test
  void replyEmailWithConsentIsAccepted() {
    long id = inquiry(", reply_email, consented_at", ", 'me@example.com', now()");

    assertThat(id).isPositive();
  }

  @Test
  void closedInquiryRecordsWhenItClosed() {
    long id = inquiry("", "");

    jdbc.update("update app.inquiries set status = 'done', closed_at = now() where id = ?", id);

    assertThat(
            jdbc.queryForObject(
                "select closed_at is not null from app.inquiries where id = ?", Boolean.class, id))
        .isTrue();
  }

  @Test
  void closedInquiryWithoutClosedAtIsRejected() {
    long id = inquiry("", "");

    assertViolates(
        "inquiries_closed_at_check",
        () -> jdbc.update("update app.inquiries set status = 'rejected' where id = ?", id));
  }

  @Test
  void openInquiryCannotHaveClosedAt() {
    assertViolates("inquiries_closed_at_check", () -> inquiry(", closed_at", ", now()"));
  }

  // UX 제안 P11, POL-NAME-07: 출연자 페이지 노출 상태
  @Test
  void peopleArePublicByDefault() {
    jdbc.update(
        "insert into app.people (public_id, slug, name) values ('c000000001', 'mukgo', '먹고')");

    assertThat(jdbc.queryForObject("select visibility from app.people", String.class))
        .isEqualTo("public");
  }

  @Test
  void peopleVisibilityIsOneOfTheKnownStates() {
    assertViolates(
        "people_visibility_check",
        () ->
            jdbc.update(
                "insert into app.people (public_id, slug, name, visibility)"
                    + " values ('c000000001', 'mukgo', '먹고', 'secret')"));
  }

  // 12장 제안 6: 가게의 지금 유효한 노출 조치를 인덱스로 찾는다
  @Test
  void activeRestrictionLookupUsesAnIndex() {
    jdbc.execute("set local enable_seqscan = off");

    String plan =
        String.join(
            "\n",
            jdbc.queryForList(
                "explain select 1 from app.place_restrictions where place_id = 1"
                    + " and starts_at <= now() and (ends_at is null or ends_at > now())",
                String.class));

    assertThat(plan).contains("place_restrictions_place_id_ends_at_idx");
  }

  @Test
  void appRoleCanReadTheNewColumns() {
    assertThat(
            jdbc.queryForObject(
                "select has_column_privilege('matfollow_app', 'app.inquiries', 'closed_at',"
                    + " 'UPDATE') and has_column_privilege('matfollow_app', 'app.people',"
                    + " 'visibility', 'UPDATE')",
                Boolean.class))
        .isTrue();
  }
}
