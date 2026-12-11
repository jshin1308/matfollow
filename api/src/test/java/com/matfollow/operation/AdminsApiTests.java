package com.matfollow.operation;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import com.matfollow.shared.security.Permission;
import com.matfollow.support.OperatorLogins;
import com.matfollow.support.OperatorLogins.Operator;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 관리자 목록·해제와 권한 목록(F-15, API 명세서 9.7, FR-ADMIN-35, FR-AUTH-04). */
@ApiTest
class AdminsApiTests {

  static final JsonMapper JSON = JsonMapper.builder().build();

  @Autowired MockMvcTester mvc;
  @Autowired OperatorLogins logins;
  @Autowired JdbcTemplate jdbc;

  @Test
  void ownerListsActiveAdminsWithAnEtag() throws Exception {
    Operator owner = logins.createOperator("owner");
    Operator operator = logins.createOperator("operator");
    Cookie session = logins.twoFactorLogin(mvc, owner);

    MvcTestResult result = mvc.get().uri("/api/v1/admin/admins").cookie(session).exchange();

    assertThat(result).hasStatusOk().hasHeader("Cache-Control", "no-store");
    JsonNode item = item(result, operator.publicId());
    assertThat(item.path("id").asString()).isEqualTo(adminId(operator));
    assertThat(item.path("role").path("code").asString()).isEqualTo("operator");
    assertThat(item.path("role").path("name").asString()).isEqualTo("운영자");
    assertThat(item.path("etag").asString()).startsWith("\"").endsWith("\"");
    assertThat(item.path("endsAt").isNull()).isTrue();
  }

  @Test
  void revokeEndsTheAppointmentAndEveryOneOfThatPersonsSessions() throws Exception {
    Operator owner = logins.createOperator("owner");
    Operator operator = logins.createOperator("operator");
    Cookie ownerSession = logins.twoFactorLogin(mvc, owner);
    Cookie operatorSession = logins.login(mvc, operator);
    String etag = etag(ownerSession, operator);

    MvcTestResult result = revoke(ownerSession, adminId(operator), etag);

    assertThat(result).hasStatusOk();
    assertThat(result).bodyJson().extractingPath("$.endsAt").isNotNull();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from auth.spring_session where principal_name = ?",
                Integer.class,
                operator.userId().toString()))
        .isZero();
    assertThat(mvc.get().uri("/api/v1/admin/me").cookie(operatorSession))
        .hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from app.admin_audit_logs where admin_id = ? and action = 'revoke'"
                    + " and target_table = 'admins' and subject_user_id = ?",
                Integer.class,
                owner.userId(),
                operator.userId()))
        .isOne();
  }

  @Test
  void revokeNeedsTheCurrentEtag() throws Exception {
    Operator owner = logins.createOperator("owner");
    Operator operator = logins.createOperator("operator");
    Cookie session = logins.twoFactorLogin(mvc, owner);

    MvcTestResult missing = revoke(session, adminId(operator), null);
    assertThat(missing).hasStatus(HttpStatus.PRECONDITION_REQUIRED);
    assertThat(missing).bodyJson().extractingPath("$.code").isEqualTo("PRECONDITION_REQUIRED");

    MvcTestResult stale = revoke(session, adminId(operator), "\"stale\"");
    assertThat(stale).hasStatus(HttpStatus.PRECONDITION_FAILED);
    assertThat(stale).bodyJson().extractingPath("$.code").isEqualTo("PRECONDITION_FAILED");
  }

  @Test
  void unknownAdminIsNotFound() throws Exception {
    Cookie session = logins.twoFactorLogin(mvc, logins.createOperator("owner"));

    assertThat(revoke(session, "999999999", "\"x\"")).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(revoke(session, "abc", "\"x\"")).hasStatus(HttpStatus.BAD_REQUEST);
  }

  @Test
  void permissionsListEveryPermissionInCode() throws Exception {
    Cookie session = logins.twoFactorLogin(mvc, logins.createOperator("owner"));

    assertThat(mvc.get().uri("/api/v1/admin/permissions").cookie(session))
        .bodyJson()
        .extractingPath("$.items")
        .asArray()
        .hasSize(Permission.values().length)
        .contains("place.edit", "admin.manage");
  }

  private MvcTestResult revoke(Cookie session, String id, String etag) {
    var request =
        mvc.post()
            .uri("/api/v1/admin/admins/{id}:revoke", id)
            .cookie(session)
            .header("X-XSRF-TOKEN", OperatorLogins.csrfToken(mvc, session));
    if (etag != null) {
      request = request.header("If-Match", etag);
    }
    return request.exchange();
  }

  private String etag(Cookie session, Operator operator) throws Exception {
    return item(
            mvc.get().uri("/api/v1/admin/admins").cookie(session).exchange(), operator.publicId())
        .path("etag")
        .asString();
  }

  private static JsonNode item(MvcTestResult result, String publicId) throws Exception {
    for (JsonNode item : JSON.readTree(result.getResponse().getContentAsString()).path("items")) {
      if (item.path("publicId").asString().equals(publicId)) {
        return item;
      }
    }
    throw new AssertionError("목록에 없음: " + publicId);
  }

  private String adminId(Operator operator) {
    return jdbc.queryForObject(
            "select id from app.admins where user_id = ? and ends_at is null",
            Long.class,
            operator.userId())
        .toString();
  }
}
