package com.matfollow.operation.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import com.matfollow.support.FakePasskey;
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
import tools.jackson.databind.json.JsonMapper;

/**
 * 패스키 2단계 인증(FR-AUTH-02, POL-AUTH-01·06, API 명세서 9.1, 결정 기록 0020). 가짜 인증기({@link FakePasskey})로 실제
 * 등록·인증 흐름을 거친다.
 */
@ApiTest
class PasskeyTests {

  static final String ORIGIN = "http://localhost:3000";
  static final JsonMapper JSON = JsonMapper.builder().build();

  @Autowired MockMvcTester mvc;
  @Autowired OperatorLogins logins;
  @Autowired JdbcTemplate jdbc;

  @Test
  void firstPasskeyIsRegisteredWithOnlyTheSocialLogin() throws Exception {
    Operator operator = logins.createOperator("operator");
    Cookie session = logins.login(mvc, operator);
    var passkey = new FakePasskey(ORIGIN);

    MvcTestResult options = post(session, "/api/v1/admin/me/passkeys:createOptions", null);
    assertThat(options).hasStatusOk().hasHeader("Cache-Control", "no-store");
    var json = assertThat(options).bodyJson();
    json.extractingPath("$.rp.id").isEqualTo("localhost");
    json.extractingPath("$.user.name").isEqualTo(operator.userId().toString());
    json.extractingPath("$.attestation").isEqualTo("none");
    json.extractingPath("$.authenticatorSelection.residentKey").isEqualTo("required");

    MvcTestResult registered =
        post(
            session,
            "/api/v1/admin/me/passkeys",
            Map.of(
                "label",
                "휴대폰",
                "credential",
                passkey.register(options.getResponse().getContentAsString())));

    assertThat(registered).hasStatus(HttpStatus.CREATED);
    assertThat(registered).bodyJson().extractingPath("$.id").isEqualTo(passkey.id());
    assertThat(registered).bodyJson().extractingPath("$.label").isEqualTo("휴대폰");
    assertThat(passkeyCount(operator)).isEqualTo(1);
    assertThat(auditCount(operator, "passkey_register")).isEqualTo(1);
  }

  @Test
  void passkeyLoginAddsTheSecondFactorAndRenewsTheSession() throws Exception {
    Operator operator = logins.createOperator("operator");
    Cookie session = logins.login(mvc, operator);
    // 화면은 이 값으로 첫 패스키 등록과 패스키 인증 중 어디로 보낼지 고른다.
    assertThat(mvc.get().uri("/api/v1/admin/me").cookie(session))
        .bodyJson()
        .extractingPath("$.hasPasskey")
        .isEqualTo(false);
    var passkey = new FakePasskey(ORIGIN);
    register(session, passkey, "노트북");
    assertThat(mvc.get().uri("/api/v1/admin/me").cookie(session))
        .bodyJson()
        .extractingPath("$.hasPasskey")
        .isEqualTo(true);

    MvcTestResult login = passkeyLogin(session, passkey);

    assertThat(login).hasStatus(HttpStatus.NO_CONTENT);
    Cookie renewed = login.getResponse().getCookie(OperatorLogins.SESSION_COOKIE);
    assertThat(renewed).isNotNull();
    assertThat(OperatorLogins.sessionId(renewed)).isNotEqualTo(OperatorLogins.sessionId(session));
    assertThat(mvc.get().uri("/api/v1/admin/me").cookie(renewed))
        .bodyJson()
        .extractingPath("$.factors")
        .asArray()
        .containsExactly("oauth2", "passkey");
    assertThat(mvc.get().uri("/api/v1/admin/me/passkeys").cookie(renewed)).hasStatusOk();
  }

  @Test
  void adminApiWithOnlyTheSocialLoginNeedsTheSecondFactor() {
    Cookie session = logins.login(mvc, logins.createOperator("operator"));

    var result = mvc.get().uri("/api/v1/admin/me/passkeys").cookie(session).exchange();

    assertThat(result)
        .hasStatus(HttpStatus.FORBIDDEN)
        .hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("MFA_REQUIRED");
    assertThat(mvc.get().uri("/api/v1/admin/me").cookie(session)).hasStatusOk();
  }

  @Test
  void anotherPasskeyNeedsTheSecondFactor() throws Exception {
    Operator operator = logins.createOperator("operator");
    Cookie session = logins.login(mvc, operator);
    var first = new FakePasskey(ORIGIN);
    register(session, first, "휴대폰");

    MvcTestResult denied = post(session, "/api/v1/admin/me/passkeys:createOptions", null);
    assertThat(denied).hasStatus(HttpStatus.FORBIDDEN);
    assertThat(denied).bodyJson().extractingPath("$.code").isEqualTo("MFA_REQUIRED");

    Cookie verified = passkeyLogin(session, first).getResponse().getCookie("__session");
    register(verified, new FakePasskey(ORIGIN), "노트북");
    assertThat(passkeyCount(operator)).isEqualTo(2);
  }

  @Test
  void passkeysAreListedAndTheLastOneCannotBeRemoved() throws Exception {
    Operator operator = logins.createOperator("operator");
    Cookie session = logins.login(mvc, operator);
    var phone = new FakePasskey(ORIGIN);
    register(session, phone, "휴대폰");
    Cookie verified = passkeyLogin(session, phone).getResponse().getCookie("__session");
    var laptop = new FakePasskey(ORIGIN);
    register(verified, laptop, "노트북");

    var list = assertThat(mvc.get().uri("/api/v1/admin/me/passkeys").cookie(verified)).bodyJson();
    list.extractingPath("$.items[*].label").asArray().containsExactly("휴대폰", "노트북");
    list.extractingPath("$.items[0].lastUsedAt").isNotNull();

    assertThat(delete(verified, laptop.id())).hasStatus(HttpStatus.NO_CONTENT);
    assertThat(auditCount(operator, "passkey_delete")).isEqualTo(1);

    MvcTestResult last = delete(verified, phone.id());
    assertThat(last).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
    assertThat(last).bodyJson().extractingPath("$.code").isEqualTo("LAST_PASSKEY_REQUIRED");
    assertThat(passkeyCount(operator)).isEqualTo(1);
  }

  @Test
  void anotherOperatorsPasskeyIsNotFound() throws Exception {
    Operator owner = logins.createOperator("operator");
    Cookie ownerSession = logins.login(mvc, owner);
    var ownerPasskey = new FakePasskey(ORIGIN);
    register(ownerSession, ownerPasskey, "휴대폰");
    register(
        passkeyLogin(ownerSession, ownerPasskey).getResponse().getCookie("__session"),
        new FakePasskey(ORIGIN),
        "노트북");

    Operator other = logins.createOperator("operator");
    Cookie otherSession = logins.login(mvc, other);
    var otherPasskey = new FakePasskey(ORIGIN);
    register(otherSession, otherPasskey, "휴대폰");
    Cookie otherVerified =
        passkeyLogin(otherSession, otherPasskey).getResponse().getCookie("__session");

    MvcTestResult result = delete(otherVerified, ownerPasskey.id());

    assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(passkeyCount(owner)).isEqualTo(2);
  }

  @Test
  void passkeyOfAnotherOperatorDoesNotCompleteTheLogin() throws Exception {
    Operator owner = logins.createOperator("operator");
    var ownerPasskey = new FakePasskey(ORIGIN);
    register(logins.login(mvc, owner), ownerPasskey, "휴대폰");
    Cookie otherSession = logins.login(mvc, logins.createOperator("operator"));

    MvcTestResult result = passkeyLogin(otherSession, ownerPasskey);

    assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("PASSKEY_REJECTED");
    assertThat(mvc.get().uri("/api/v1/admin/me").cookie(otherSession))
        .bodyJson()
        .extractingPath("$.factors")
        .asArray()
        .containsExactly("oauth2");
  }

  @Test
  void passkeyLoginFromAnotherOriginIsRejected() throws Exception {
    Cookie session = logins.login(mvc, logins.createOperator("operator"));
    var passkey = new FakePasskey(ORIGIN);
    register(session, passkey, "휴대폰");

    MvcTestResult result = passkeyLogin(session, passkey.origin("https://evil.example"));

    assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("PASSKEY_REJECTED");
  }

  @Test
  void revokedOperatorLosesTheTwoFactorSession() throws Exception {
    Operator operator = logins.createOperator("operator");
    Cookie session = logins.login(mvc, operator);
    var passkey = new FakePasskey(ORIGIN);
    register(session, passkey, "휴대폰");
    Cookie verified = passkeyLogin(session, passkey).getResponse().getCookie("__session");
    jdbc.update("update app.admins set ends_at = now() where user_id = ?", operator.userId());

    assertThat(mvc.get().uri("/api/v1/admin/me/passkeys").cookie(verified))
        .hasStatus(HttpStatus.UNAUTHORIZED);
  }

  @Test
  void passkeyLoginNeedsTheSocialLoginFirst() {
    var result =
        mvc.post()
            .uri("/api/webauthn/authenticate/options")
            .contentType(MediaType.APPLICATION_JSON)
            .exchange();

    // 세션이 없으면 CSRF 토큰도 없어 CSRF 검사에서 먼저 막힌다. 어느 쪽이든 인증 옵션을 받지 못한다.
    assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("CSRF_INVALID");
  }

  @Test
  void registrationFromAnotherOriginIsRejected() throws Exception {
    Operator operator = logins.createOperator("operator");
    Cookie session = logins.login(mvc, operator);
    var passkey = new FakePasskey("https://evil.example");
    String options =
        post(session, "/api/v1/admin/me/passkeys:createOptions", null)
            .getResponse()
            .getContentAsString();

    MvcTestResult result =
        post(
            session,
            "/api/v1/admin/me/passkeys",
            Map.of("label", "휴대폰", "credential", passkey.register(options)));

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("PASSKEY_INVALID");
    assertThat(passkeyCount(operator)).isZero();
  }

  @Test
  void registrationWithoutOptionsIsRejected() {
    Cookie session = logins.login(mvc, logins.createOperator("operator"));

    MvcTestResult result =
        post(
            session,
            "/api/v1/admin/me/passkeys",
            Map.of(
                "label",
                "휴대폰",
                "credential",
                new FakePasskey(ORIGIN)
                    .register(
                        "{\"rp\":{\"id\":\"localhost\"},\"user\":{\"id\":\"AA\"},\"challenge\":\"AA\"}")));

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("PASSKEY_INVALID");
  }

  @Test
  void registrationNeedsALabel() throws Exception {
    Cookie session = logins.login(mvc, logins.createOperator("operator"));
    String options =
        post(session, "/api/v1/admin/me/passkeys:createOptions", null)
            .getResponse()
            .getContentAsString();

    MvcTestResult result =
        post(
            session,
            "/api/v1/admin/me/passkeys",
            Map.of("label", " ", "credential", new FakePasskey(ORIGIN).register(options)));

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("VALIDATION_FAILED");
  }

  private void register(Cookie session, FakePasskey passkey, String label) throws Exception {
    String options =
        post(session, "/api/v1/admin/me/passkeys:createOptions", null)
            .getResponse()
            .getContentAsString();
    MvcTestResult result =
        post(
            session,
            "/api/v1/admin/me/passkeys",
            Map.of("label", label, "credential", passkey.register(options)));
    assertThat(result).hasStatus(HttpStatus.CREATED);
  }

  private MvcTestResult passkeyLogin(Cookie session, FakePasskey passkey) throws Exception {
    MvcTestResult options = post(session, "/api/webauthn/authenticate/options", null);
    assertThat(options).hasStatusOk();
    return post(
        session,
        "/api/login/webauthn",
        passkey.authenticate(options.getResponse().getContentAsString()));
  }

  private MvcTestResult post(Cookie session, String uri, Object body) {
    var request =
        mvc.post()
            .uri(uri)
            .cookie(session)
            .header("X-XSRF-TOKEN", OperatorLogins.csrfToken(mvc, session))
            .contentType(MediaType.APPLICATION_JSON);
    if (body != null) {
      request = request.content(JSON.writeValueAsString(body));
    }
    return request.exchange();
  }

  private MvcTestResult delete(Cookie session, String credentialId) {
    return mvc.delete()
        .uri("/api/v1/admin/me/passkeys/{id}", credentialId)
        .cookie(session)
        .header("X-XSRF-TOKEN", OperatorLogins.csrfToken(mvc, session))
        .exchange();
  }

  private int passkeyCount(Operator operator) {
    return jdbc.queryForObject(
        "select count(*) from auth.user_credentials c join auth.user_entities e"
            + " on e.id = c.user_entity_user_id where e.name = ?",
        Integer.class,
        operator.userId().toString());
  }

  private int auditCount(Operator operator, String action) {
    return jdbc.queryForObject(
        "select count(*) from app.admin_audit_logs where admin_id = ? and action = ?",
        Integer.class,
        operator.userId(),
        action);
  }
}
