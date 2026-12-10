package com.matfollow.operation;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import com.matfollow.support.OperatorLogins;
import com.matfollow.support.OperatorLogins.Operator;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 소유자가 다른 운영자의 패스키를 초기화한다(POL-AUTH-06 ②③, FR-AUTH-05, 결정 기록 0023). */
@ApiTest
class PasskeyResetTests {

  static final JsonMapper JSON = JsonMapper.builder().build();
  static final String REASON = "영상통화로 본인 확인";

  @Autowired MockMvcTester mvc;
  @Autowired OperatorLogins logins;
  @Autowired JdbcTemplate jdbc;

  @Test
  void ownerResetsAnotherOperatorsPasskeysAndEveryoneIsNotified() throws Exception {
    alertEmails("[\"ops@example.com\", \"owner@example.com\"]");
    Cookie owner = logins.twoFactorLogin(mvc, logins.createOperator("owner"));
    Operator target = logins.createOperator("operator");
    Cookie targetSession = logins.twoFactorLogin(mvc, target);
    assertThat(passkeys(target)).isOne();

    MvcTestResult reset = reset(owner, target, REASON, true);

    assertThat(reset).hasStatusOk();
    assertThat(passkeys(target)).isZero();
    assertThat(mvc.get().uri("/api/v1/admin/me").cookie(targetSession))
        .hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from app.admin_audit_logs where action = 'passkey_reset'"
                    + " and subject_user_id = ? and reason = ?",
                Integer.class,
                target.userId(),
                REASON))
        .isOne();
    assertThat(
            jdbc.queryForList(
                "select to_email from app.mail_outbox where template = 'passkey_reset'"
                    + " and payload ->> 'publicId' = ? order by to_email",
                String.class,
                target.publicId()))
        .containsExactly("ops@example.com", "owner@example.com");
    // 운영자는 다음 로그인 때 1단계 세션으로 새 패스키를 등록한다(첫 패스키 예외).
    assertThat(logins.twoFactorLogin(mvc, target)).isNotNull();
  }

  @Test
  void resetNeedsSomewhereToSendTheNotice() throws Exception {
    alertEmails("[]");
    Cookie owner = logins.twoFactorLogin(mvc, logins.createOperator("owner"));
    Operator target = logins.createOperator("operator");
    logins.twoFactorLogin(mvc, target);

    MvcTestResult reset = reset(owner, target, REASON, true);

    assertThat(reset).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
    assertThat(passkeys(target)).isOne();
  }

  @Test
  void ownersCannotResetTheirOwnPasskeysHere() throws Exception {
    alertEmails("[\"ops@example.com\"]");
    Operator owner = logins.createOperator("owner");
    Cookie session = logins.twoFactorLogin(mvc, owner);

    assertThat(reset(session, owner, REASON, true)).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
    assertThat(passkeys(owner)).isOne();
  }

  @Test
  void resetNeedsAReasonAndTheCurrentEtag() throws Exception {
    alertEmails("[\"ops@example.com\"]");
    Cookie owner = logins.twoFactorLogin(mvc, logins.createOperator("owner"));
    Operator target = logins.createOperator("operator");

    assertThat(reset(owner, target, " ", true)).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(reset(owner, target, REASON, false)).hasStatus(HttpStatus.PRECONDITION_REQUIRED);
  }

  private MvcTestResult reset(Cookie session, Operator target, String reason, boolean withEtag)
      throws Exception {
    JsonNode admin = admin(session, target);
    var request =
        mvc.post()
            .uri("/api/v1/admin/admins/{id}:resetPasskeys", admin.path("id").asString())
            .cookie(session)
            .header("X-XSRF-TOKEN", OperatorLogins.csrfToken(mvc, session))
            .contentType(MediaType.APPLICATION_JSON)
            .content(JSON.writeValueAsString(Map.of("reason", reason)));
    if (withEtag) {
      request = request.header("If-Match", admin.path("etag").asString());
    }
    return request.exchange();
  }

  private JsonNode admin(Cookie session, Operator target) throws Exception {
    MvcTestResult list = mvc.get().uri("/api/v1/admin/admins").cookie(session).exchange();
    for (JsonNode item : JSON.readTree(list.getResponse().getContentAsString()).path("items")) {
      if (item.path("publicId").asString().equals(target.publicId())) {
        return item;
      }
    }
    throw new AssertionError("목록에 없음: " + target.publicId());
  }

  private int passkeys(Operator operator) {
    return jdbc.queryForObject(
        "select count(*) from auth.user_credentials c join auth.user_entities e"
            + " on e.id = c.user_entity_user_id where e.name = ?",
        Integer.class,
        operator.userId().toString());
  }

  private void alertEmails(String recipients) {
    jdbc.update(
        "update app.site_settings set value = cast(? as jsonb) where key = 'operator_alert_emails'",
        "{\"recipients\": " + recipients + "}");
  }
}
