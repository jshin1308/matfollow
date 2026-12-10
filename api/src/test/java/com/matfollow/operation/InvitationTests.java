package com.matfollow.operation;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import com.matfollow.support.OperatorLogins;
import com.matfollow.support.OperatorLogins.Operator;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 초대 링크로 운영자 등록(F-15, FR-ADMIN-35, 결정 기록 0022). */
@ApiTest
class InvitationTests {

  static final JsonMapper JSON = JsonMapper.builder().build();

  @Autowired MockMvcTester mvc;
  @Autowired OperatorLogins logins;
  @Autowired JdbcTemplate jdbc;

  @Test
  void inviteeBecomesAnOperatorByLoggingInThroughTheInvitation() throws Exception {
    Operator owner = logins.createOperator("owner");
    Cookie ownerSession = logins.twoFactorLogin(mvc, owner);
    JsonNode invitation = invite(ownerSession, "operator", "새 운영자");
    String subject = "kakao-" + UUID.randomUUID();

    MvcTestResult claimed = claim(invitation.path("token").asString(), null);
    assertThat(claimed).hasStatus(HttpStatus.NO_CONTENT);
    Cookie session = claimed.getResponse().getCookie(OperatorLogins.SESSION_COOKIE);
    MvcTestResult callback = logins.finish(mvc, logins.start(mvc, session), subject);

    assertThat(callback).hasStatus(HttpStatus.FOUND).hasRedirectedUrl("/admin");
    Cookie operatorSession = callback.getResponse().getCookie(OperatorLogins.SESSION_COOKIE);
    var me = assertThat(mvc.get().uri("/api/v1/admin/me").cookie(operatorSession)).bodyJson();
    me.extractingPath("$.nickname").isEqualTo("새 운영자");
    me.extractingPath("$.role.code").isEqualTo("operator");
    me.extractingPath("$.factors").asArray().containsExactly("oauth2");
    UUID userId =
        jdbc.queryForObject(
            "select user_id from app.user_identities where provider = 'kakao' and subject = ?",
            UUID.class,
            subject);
    assertThat(
            jdbc.queryForObject(
                "select accepted_user_id from app.admin_invitations where id = ?",
                UUID.class,
                Long.parseLong(invitation.path("id").asString())))
        .isEqualTo(userId);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from app.admin_audit_logs where action = 'grant'"
                    + " and admin_id = ? and subject_user_id = ?",
                Integer.class,
                owner.userId(),
                userId))
        .isOne();
  }

  @Test
  void invitationIsSingleUse() throws Exception {
    Cookie ownerSession = logins.twoFactorLogin(mvc, logins.createOperator("owner"));
    String token = invite(ownerSession, "operator", "한 번").path("token").asString();
    Cookie session = claim(token, null).getResponse().getCookie(OperatorLogins.SESSION_COOKIE);
    logins.finish(mvc, logins.start(mvc, session), "kakao-" + UUID.randomUUID());

    MvcTestResult again = claim(token, null);

    assertThat(again).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(again).bodyJson().extractingPath("$.code").isEqualTo("INVITATION_INVALID");
  }

  @Test
  void expiredOrUnknownInvitationIsRejected() throws Exception {
    Cookie ownerSession = logins.twoFactorLogin(mvc, logins.createOperator("owner"));
    JsonNode invitation = invite(ownerSession, "operator", "만료");
    jdbc.update(
        "update app.admin_invitations set created_at = now() - interval '8 days',"
            + " expires_at = now() - interval '1 day' where id = ?",
        Long.parseLong(invitation.path("id").asString()));

    assertThat(claim(invitation.path("token").asString(), null)).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(claim("A".repeat(43), null)).hasStatus(HttpStatus.BAD_REQUEST);
  }

  @Test
  void invitationThatExpiresBeforeTheLoginCreatesNothing() throws Exception {
    Cookie ownerSession = logins.twoFactorLogin(mvc, logins.createOperator("owner"));
    JsonNode invitation = invite(ownerSession, "operator", "늦음");
    Cookie session =
        claim(invitation.path("token").asString(), null)
            .getResponse()
            .getCookie(OperatorLogins.SESSION_COOKIE);
    jdbc.update(
        "update app.admin_invitations set created_at = now() - interval '8 days',"
            + " expires_at = now() - interval '1 day' where id = ?",
        Long.parseLong(invitation.path("id").asString()));
    String subject = "kakao-" + UUID.randomUUID();

    MvcTestResult callback = logins.finish(mvc, logins.start(mvc, session), subject);

    assertThat(callback).hasRedirectedUrl("/admin/login?error=invitation_invalid");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from app.user_identities where subject = ?",
                Integer.class,
                subject))
        .isZero();
  }

  @Test
  void revokedInvitationCannotBeClaimed() throws Exception {
    Cookie ownerSession = logins.twoFactorLogin(mvc, logins.createOperator("owner"));
    JsonNode invitation = invite(ownerSession, "operator", "취소");
    JsonNode listed = listed(ownerSession, invitation.path("id").asString());
    assertThat(listed.path("status").asString()).isEqualTo("pending");

    MvcTestResult revoked =
        mvc.post()
            .uri("/api/v1/admin/invitations/{id}:revoke", invitation.path("id").asString())
            .cookie(ownerSession)
            .header("X-XSRF-TOKEN", OperatorLogins.csrfToken(mvc, ownerSession))
            .header("If-Match", listed.path("etag").asString())
            .exchange();

    assertThat(revoked).hasStatusOk();
    assertThat(revoked).bodyJson().extractingPath("$.status").isEqualTo("revoked");
    assertThat(claim(invitation.path("token").asString(), null)).hasStatus(HttpStatus.BAD_REQUEST);
  }

  @Test
  void revokedOperatorCanBeInvitedAgainAsTheSameMember() throws Exception {
    Cookie ownerSession = logins.twoFactorLogin(mvc, logins.createOperator("owner"));
    Operator former = logins.createOperator("operator");
    jdbc.update("update app.admins set ends_at = now() where user_id = ?", former.userId());
    String token = invite(ownerSession, "operator", "복귀").path("token").asString();
    Cookie session = claim(token, null).getResponse().getCookie(OperatorLogins.SESSION_COOKIE);

    MvcTestResult callback = logins.finish(mvc, logins.start(mvc, session), former.subject());

    assertThat(callback).hasRedirectedUrl("/admin");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from app.admins where user_id = ?",
                Integer.class,
                former.userId()))
        .isEqualTo(2);
  }

  @Test
  void claimFromAnotherSiteIsRejected() {
    MvcTestResult result = claim("A".repeat(43), "https://evil.example");

    assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("CSRF_INVALID");
  }

  @Test
  void claimWithoutAnOriginIsAcceptedOnlyFromTheSameOrigin() {
    MvcTestResult crossSite = claimWithoutOrigin("cross-site");
    assertThat(crossSite).hasStatus(HttpStatus.FORBIDDEN);
    assertThat(crossSite).bodyJson().extractingPath("$.code").isEqualTo("CSRF_INVALID");
    assertThat(claimWithoutOrigin(null)).hasStatus(HttpStatus.FORBIDDEN);

    MvcTestResult sameOrigin = claimWithoutOrigin("same-origin");
    assertThat(sameOrigin).bodyJson().extractingPath("$.code").isEqualTo("INVITATION_INVALID");
  }

  @Test
  void invitationNeedsAnExistingRole() throws Exception {
    Cookie ownerSession = logins.twoFactorLogin(mvc, logins.createOperator("owner"));

    MvcTestResult result =
        OperatorLogins.postJson(
            mvc,
            ownerSession,
            "/api/v1/admin/invitations",
            Map.of("roleCode", "nosuchrole", "nickname", "없음"));

    assertThat(result).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
  }

  private JsonNode invite(Cookie session, String role, String nickname) throws Exception {
    MvcTestResult result =
        OperatorLogins.postJson(
            mvc,
            session,
            "/api/v1/admin/invitations",
            Map.of("roleCode", role, "nickname", nickname));
    assertThat(result).hasStatus(HttpStatus.CREATED);
    JsonNode body = JSON.readTree(result.getResponse().getContentAsString());
    assertThat(body.path("token").asString()).matches("[A-Za-z0-9_-]{43}");
    assertThat(body.path("status").asString()).isEqualTo("pending");
    return body;
  }

  private JsonNode listed(Cookie session, String id) throws Exception {
    MvcTestResult list = mvc.get().uri("/api/v1/admin/invitations").cookie(session).exchange();
    for (JsonNode item : JSON.readTree(list.getResponse().getContentAsString()).path("items")) {
      if (item.path("id").asString().equals(id)) {
        assertThat(item.has("token")).isFalse();
        return item;
      }
    }
    throw new AssertionError("목록에 없음: " + id);
  }

  private MvcTestResult claim(String token, String origin) {
    return mvc.post()
        .uri("/api/v1/admin-invitations:claim")
        .header("Origin", (origin != null) ? origin : OperatorLogins.PASSKEY_ORIGIN)
        .contentType(MediaType.APPLICATION_JSON)
        .content(JSON.writeValueAsString(Map.of("token", token)))
        .exchange();
  }

  private MvcTestResult claimWithoutOrigin(String fetchSite) {
    var request =
        mvc.post()
            .uri("/api/v1/admin-invitations:claim")
            .contentType(MediaType.APPLICATION_JSON)
            .content(JSON.writeValueAsString(Map.of("token", "A".repeat(43))));
    if (fetchSite != null) {
      request = request.header("Sec-Fetch-Site", fetchSite);
    }
    return request.exchange();
  }
}
