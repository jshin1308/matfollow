package com.matfollow.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** ERD 도구의 smoke-behaviors.sql(v16~v19 동작 규칙 20가지, 기대 오류 13개)을 옮긴 시험. 번호는 원본 번호다. */
class SmokeBehaviorTests extends DbTestSupport {

  // 1
  @Test
  void visitsArePublishedOneByOne() {
    long media = mediaItem("v000000001");
    long published = place("p000000003");
    long skipped = place("p000000004");

    jdbc.update(
        "insert into app.visits (place_id, media_item_id, status, published_at)"
            + " values (?, ?, 'published', now())",
        published,
        media);
    jdbc.update(
        "insert into app.visits (place_id, media_item_id, status, skip_reason)"
            + " values (?, ?, 'skipped', 'unidentifiable')",
        skipped,
        media);

    assertThat(jdbc.queryForList("select status from app.visits order by status", String.class))
        .containsExactly("published", "skipped");
  }

  // 2
  @Test
  void publishedVisitNeedsPublishedAt() {
    long media = mediaItem("v000000001");
    long placeId = place("p000000003");

    assertViolates(
        "visits_published_check",
        () ->
            jdbc.update(
                "insert into app.visits (place_id, media_item_id, status)"
                    + " values (?, ?, 'published')",
                placeId,
                media));
  }

  // 3
  @Test
  void onlyOneActiveVisitPerPlaceAndMedia() {
    long media = mediaItem("v000000001");
    long placeId = place("p000000003");
    insertPublishedVisit(placeId, media);

    assertViolates("visits_place_id_media_item_id_key", () -> insertPublishedVisit(placeId, media));
  }

  // 4
  @Test
  void unlinkedVisitKeepsItsRowAndAllowsRelinking() {
    long media = mediaItem("v000000001");
    long placeId = place("p000000003");
    insertPublishedVisit(placeId, media);

    jdbc.update(
        "update app.visits set status = 'unlinked', skip_reason = 'wrong_place',"
            + " deleted_at = now() where place_id = ?",
        placeId);
    jdbc.update("insert into app.visits (place_id, media_item_id) values (?, ?)", placeId, media);

    assertThat(jdbc.queryForObject("select count(*) from app.visits", Integer.class)).isEqualTo(2);
  }

  // 5
  @Test
  void adminRevokeAndRegrantKeepsHistory() {
    UUID userId = user("abcde12345");
    admin(userId, "owner");

    jdbc.update(
        "update app.admins set ends_at = now() + interval '1 second' where user_id = ?", userId);
    jdbc.update(
        "insert into app.admins (user_id, role_code, starts_at)"
            + " values (?, 'owner', now() + interval '2 second')",
        userId);

    assertThat(
            jdbc.queryForObject(
                "select count(*) from app.admins where user_id = ?", Integer.class, userId))
        .isEqualTo(2);
  }

  // 6
  @Test
  void onlyOneActiveAdminGrantPerUser() {
    UUID userId = user("abcde12345");
    admin(userId, "owner");

    assertViolates("admins_user_id_active_key", () -> admin(userId, "operator"));
  }

  // 7
  @Test
  void statusHistoryDrivesPlaceStatus() {
    long placeId = place("p000000001");

    insertStatusEvent(placeId, "closed", "license", "2026-11-30");
    assertThat(placeStatus(placeId))
        .containsEntry("status", "closed")
        .containsEntry("status_source", "license")
        .containsEntry("closed_on", java.sql.Date.valueOf("2026-11-30"));

    insertStatusEvent(placeId, "open", "admin", "2026-12-05");
    assertThat(placeStatus(placeId))
        .containsEntry("status", "open")
        .containsEntry("status_source", "admin")
        .containsEntry("closed_on", null);
  }

  // 7(덧붙임): 늦게 들어온 옛날 이력은 현재 상태를 바꾸지 않는다.
  @Test
  void olderStatusEventDoesNotOverrideNewerOne() {
    long placeId = place("p000000001");
    insertStatusEvent(placeId, "open", "admin", "2026-12-05");

    insertStatusEvent(placeId, "closed", "license", "2026-11-30");

    assertThat(placeStatus(placeId)).containsEntry("status", "open");
  }

  // 8
  @Test
  void statusHistoryIsAppendOnly() {
    long placeId = place("p000000001");
    insertStatusEvent(placeId, "closed", "license", "2026-11-30");

    assertSqlState(
        RESTRICT_VIOLATION,
        () -> jdbc.update("update app.place_status_events set status = 'open'"));
  }

  // 8(덧붙임): 관리자 활동 기록도 쌓기만 한다.
  @Test
  void adminAuditLogsAreAppendOnly() {
    UUID adminId = user("abcde12345");
    jdbc.update(
        "insert into app.admin_audit_logs (occurred_at, admin_id, action, target_table, target_id,"
            + " client_ip) values (now(), ?, 'update', 'places', '1', '203.0.113.1')",
        adminId);

    assertSqlState(RESTRICT_VIOLATION, () -> jdbc.update("delete from app.admin_audit_logs"));
  }

  // 9
  @Test
  void namesMustBeNfcNormalized() {
    assertViolates(
        "places_name_check",
        () ->
            jdbc.update(
                "insert into app.places (public_id, slug, source, name, address)"
                    + " values ('p000000009', 'nfd', 'manual', normalize('을지로 집', NFD), '서울')"));
  }

  // 10
  @Test
  void sigunguCodeIsFiveDigits() {
    assertViolates(
        "places_sigungu_code_check",
        () ->
            jdbc.update(
                "insert into app.places (public_id, slug, source, name, address, sigungu_code)"
                    + " values ('p000000010', 'sg', 'manual', '가게', '서울', '11-140')"));
  }

  // 11
  @Test
  void isoSundayNfcNameAndSigunguAreAccepted() {
    long placeId = place("p000000001");

    jdbc.update(
        "insert into app.place_hours (place_id, weekday, is_day_off) values (?, 7, true)", placeId);
    jdbc.update(
        "insert into app.places (public_id, slug, source, name, address, sigungu_code)"
            + " values ('p000000011', 'ok', 'manual', normalize('을지로 집', NFC), '서울', '11140')");

    assertThat(
            jdbc.queryForObject(
                "select count(*) from app.place_hours where weekday = 7", Integer.class))
        .isEqualTo(1);
  }

  // 12
  @Test
  void userIdIsGeneratedByUsAndIdentityIsLinked() {
    UUID userId = user("newuser001");

    jdbc.update(
        "insert into app.user_identities (user_id, provider, subject) values (?, 'kakao', 'k123')",
        userId);

    assertThat(userId).isNotNull();
  }

  // 13
  @Test
  void sameSocialAccountCannotBeLinkedTwice() {
    UUID first = user("newuser001");
    UUID second = user("abcde12345");
    linkKakao(first, "k123");

    assertViolates("user_identities_provider_subject_key", () -> linkKakao(second, "k123"));
  }

  // 13(덧붙임): 연결을 끊으면(삭제 표시) 같은 계정을 다시 연결할 수 있다.
  @Test
  void deletedIdentityCanBeRelinked() {
    UUID userId = user("newuser001");
    linkKakao(userId, "k123");
    jdbc.update("update app.user_identities set deleted_at = now()");

    linkKakao(userId, "k123");

    assertThat(jdbc.queryForObject("select count(*) from app.user_identities", Integer.class))
        .isEqualTo(2);
  }

  // 14
  @Test
  void unknownProviderIsRejected() {
    UUID userId = user("newuser001");

    assertViolates(
        "user_identities_provider_check",
        () ->
            jdbc.update(
                "insert into app.user_identities (user_id, provider, subject)"
                    + " values (?, 'facebook', 'f1')",
                userId));
  }

  // 15
  @Test
  void rolePermissionsUseResourceDotAction() {
    jdbc.update("insert into app.roles (code, name) values ('smoke', '시험')");
    jdbc.update(
        "insert into app.role_permissions (role_code, permission)"
            + " values ('smoke', 'place.publish'), ('smoke', 'inquiry.reply')");

    assertThat(
            jdbc.queryForObject(
                "select count(*) from app.role_permissions where role_code = 'smoke'",
                Integer.class))
        .isEqualTo(2);
  }

  // 16
  @Test
  void badPermissionNameIsRejected() {
    assertViolates(
        "role_permissions_permission_check",
        () ->
            jdbc.update(
                "insert into app.role_permissions (role_code, permission)"
                    + " values ('operator', 'PlacePublish')"));
  }

  // 17
  @Test
  void adminNeedsAnExistingRole() {
    UUID userId = user("newuser001");

    assertViolates("admins_role_code_fkey", () -> admin(userId, "editor"));
  }

  // 18
  @Test
  void privacyRequestNeedsDueDate() {
    assertViolates(
        "inquiries_privacy_due_check",
        () ->
            jdbc.update(
                "insert into app.inquiries (requester_type, type_code, body, privacy_kind)"
                    + " values ('visitor', 'privacy_request', '내 정보 지워 주세요', 'deletion')"));
  }

  // 19
  @Test
  void activeBlockedTermIsUnique() {
    jdbc.update("insert into app.blocked_terms (kind, term) values ('forbidden_phrase', '추천')");

    assertViolates(
        "blocked_terms_kind_term_key",
        () ->
            jdbc.update(
                "insert into app.blocked_terms (kind, term) values ('forbidden_phrase', '추천')"));
  }

  // 20
  @Test
  void templateVersionIsUnique() {
    jdbc.update(
        "insert into app.message_templates (code, version, subject, body)"
            + " values ('smoke_template', 1, '문의 답변', '{{이름}}님')");

    assertViolates(
        "message_templates_code_channel_lang_version_key",
        () ->
            jdbc.update(
                "insert into app.message_templates (code, version, subject, body)"
                    + " values ('smoke_template', 1, '문의 답변', 'x')"));
  }

  @Test
  void defaultRolesAreSeeded() {
    assertThat(
            jdbc.queryForList(
                "select code from app.roles where is_system order by code", String.class))
        .containsExactly("operator", "owner");
  }

  private void insertPublishedVisit(long placeId, long mediaItemId) {
    jdbc.update(
        "insert into app.visits (place_id, media_item_id, status, published_at)"
            + " values (?, ?, 'published', now())",
        placeId,
        mediaItemId);
  }

  private void insertStatusEvent(long placeId, String status, String source, String observedOn) {
    jdbc.update(
        "insert into app.place_status_events (place_id, status, source, observed_on)"
            + " values (?, ?, ?, ?::date)",
        placeId,
        status,
        source,
        observedOn);
  }

  private Map<String, Object> placeStatus(long placeId) {
    return jdbc.queryForMap(
        "select status, status_source, closed_on from app.places where id = ?", placeId);
  }

  private void linkKakao(UUID userId, String subject) {
    jdbc.update(
        "insert into app.user_identities (user_id, provider, subject) values (?, 'kakao', ?)",
        userId,
        subject);
  }
}
