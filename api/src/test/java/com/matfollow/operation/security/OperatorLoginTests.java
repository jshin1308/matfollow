package com.matfollow.operation.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import com.matfollow.support.FakeOidcProvider;
import com.matfollow.support.OperatorLogins;
import com.matfollow.support.OperatorLogins.Operator;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** 운영자 소셜 로그인(F-14, FR-AUTH-01·03, POL-ACCT-07). 가짜 OIDC 공급자로 인가 요청부터 콜백까지 실제 흐름을 거친다. */
@ApiTest
class OperatorLoginTests {

  @Autowired MockMvcTester mvc;
  @Autowired OperatorLogins logins;
  @Autowired FakeOidcProvider provider;
  @Autowired JdbcTemplate jdbc;

  @Test
  void authorizationRequestAsksOnlyForOpenIdWithNonceAndPkce() {
    var started = logins.start(mvc);

    assertThat(started.result().getResponse().getRedirectedUrl())
        .startsWith(provider.issuer() + "/authorize?");
    assertThat(started.query())
        .containsEntry("response_type", "code")
        .containsEntry("client_id", FakeOidcProvider.CLIENT_ID)
        .containsEntry("scope", "openid")
        .containsEntry("code_challenge_method", "S256")
        .containsKeys("state", "nonce", "code_challenge");
    assertThat(started.query().get("redirect_uri"))
        .isEqualTo("http://localhost/api/login/oauth2/code/kakao");
  }

  @Test
  void sessionCookieIsHttpOnlySecureAndLax() {
    var cookie = logins.start(mvc).result().getResponse().getHeader("Set-Cookie");

    assertThat(cookie)
        .startsWith(OperatorLogins.SESSION_COOKIE + "=")
        .contains("; Path=/", "; Secure", "; HttpOnly", "; SameSite=Lax");
  }

  @Test
  void registeredOperatorLogsInWithANewSessionId() {
    Operator operator = logins.createOperator("owner");
    var started = logins.start(mvc);

    var callback = logins.finish(mvc, started, operator.subject());

    assertThat(callback).hasStatus(HttpStatus.FOUND).hasRedirectedUrl("/admin");
    var session = callback.getResponse().getCookie(OperatorLogins.SESSION_COOKIE);
    assertThat(OperatorLogins.sessionId(session))
        .isNotEqualTo(OperatorLogins.sessionId(started.session()));
    assertThat(
            jdbc.queryForObject(
                "select principal_name from auth.spring_session where session_id = ?",
                String.class,
                OperatorLogins.sessionId(session)))
        .isEqualTo(operator.userId().toString());
    assertThat(mvc.get().uri("/api/v1/admin/me").cookie(session))
        .hasStatusOk()
        .bodyJson()
        .extractingPath("$.publicId")
        .isEqualTo(operator.publicId());
  }

  @Test
  void loginIsRecordedInTheActivityLog() {
    Operator operator = logins.createOperator("operator");

    logins.login(mvc, operator);

    assertThat(
            jdbc.queryForObject(
                "select last_login_at is not null from app.user_identities where subject = ?",
                Boolean.class,
                operator.subject()))
        .isTrue();
    var log =
        jdbc.queryForMap(
            """
            select action, target_table, target_id, host(client_ip) as ip
              from app.admin_audit_logs where admin_id = ?
            """,
            operator.userId());
    assertThat(log)
        .containsEntry("action", "login")
        .containsEntry("target_table", "users")
        .containsEntry("target_id", operator.publicId())
        .containsEntry("ip", "127.0.0.1");
  }

  @Test
  void unknownAccountIsRejectedWithoutCreatingRows() {
    long users = count("app.users");
    long identities = count("app.user_identities");

    var started = logins.start(mvc);
    var callback = logins.finish(mvc, started, "kakao-" + UUID.randomUUID());

    assertRejected(callback, started, "not_registered");
    assertThat(count("app.users")).isEqualTo(users);
    assertThat(count("app.user_identities")).isEqualTo(identities);
  }

  @Test
  void revokedOperatorIsRejected() {
    Operator operator = logins.createOperator("operator");
    jdbc.update("update app.admins set ends_at = now() where user_id = ?", operator.userId());

    var started = logins.start(mvc);
    assertRejected(logins.finish(mvc, started, operator.subject()), started, "not_registered");
  }

  @Test
  void disconnectedIdentityIsRejected() {
    Operator operator = logins.createOperator("operator");
    jdbc.update(
        "update app.user_identities set deleted_at = now() where user_id = ?", operator.userId());

    var started = logins.start(mvc);
    assertRejected(logins.finish(mvc, started, operator.subject()), started, "not_registered");
  }

  @Test
  void withdrawnUserIsRejected() {
    Operator operator = logins.createOperator("operator");
    jdbc.update(
        "update app.users set status = 'withdrawn', withdrawn_at = now() where id = ?",
        operator.userId());

    var started = logins.start(mvc);
    assertRejected(logins.finish(mvc, started, operator.subject()), started, "not_registered");
  }

  @Test
  void forgedStateIsRejected() {
    Operator operator = logins.createOperator("operator");
    var started = logins.start(mvc);
    String code = provider.issueCode(operator.subject(), "nonce", "challenge");

    var callback =
        mvc.get()
            .uri("/api/login/oauth2/code/kakao")
            .queryParam("code", code)
            .queryParam("state", "forged")
            .cookie(started.session())
            .exchange();

    assertRejected(callback, started, "login_failed");
  }

  /** 로그인 화면으로 돌려보내고, 그 브라우저의 세션은 로그인하지 않은 채로 남는다. */
  private void assertRejected(
      MvcTestResult callback, OperatorLogins.Started started, String error) {
    assertThat(callback)
        .hasStatus(HttpStatus.FOUND)
        .hasRedirectedUrl("/admin/login?error=" + error);
    var cookie = callback.getResponse().getCookie(OperatorLogins.SESSION_COOKIE);
    assertThat(
            mvc.get().uri("/api/v1/admin/me").cookie(cookie != null ? cookie : started.session()))
        .hasStatus(HttpStatus.UNAUTHORIZED);
  }

  private long count(String table) {
    return jdbc.queryForObject("select count(*) from " + table, Long.class);
  }
}
