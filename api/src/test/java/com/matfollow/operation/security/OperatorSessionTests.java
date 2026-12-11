package com.matfollow.operation.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import com.matfollow.shared.security.Permission;
import com.matfollow.support.OperatorLogins;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** 운영자 세션: 401·403 오류 형식, 유휴·절대 만료, CSRF, 로그아웃, 내 정보(F-14, FR-AUTH-03·06, API 명세서 7장·9.1). */
@ApiTest
class OperatorSessionTests {

  @Autowired MockMvcTester mvc;
  @Autowired OperatorLogins logins;
  @Autowired JdbcTemplate jdbc;
  @Autowired FindByIndexNameSessionRepository<? extends Session> sessions;

  @Test
  void anonymousAdminRequestIsUnauthorizedProblemWithoutSession() {
    var result = mvc.get().uri("/api/v1/admin/me").exchange();

    assertThat(result)
        .hasStatus(HttpStatus.UNAUTHORIZED)
        .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
        .hasHeader("Cache-Control", "no-store")
        .doesNotContainHeader("Set-Cookie");
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("AUTHENTICATION_REQUIRED");
    assertThat(result).bodyJson().extractingPath("$.instance").isEqualTo("/api/v1/admin/me");
  }

  @Test
  void meShowsOwnerWithEveryPermissionAndTheLoginFactor() {
    var operator = logins.createOperator("owner");
    Cookie session = logins.login(mvc, operator);

    var json = assertThat(mvc.get().uri("/api/v1/admin/me").cookie(session)).bodyJson();

    json.extractingPath("$.publicId").isEqualTo(operator.publicId());
    json.extractingPath("$.nickname").isEqualTo("운영자 " + operator.publicId().substring(0, 4));
    json.extractingPath("$.role.code").isEqualTo("owner");
    json.extractingPath("$.role.name").isEqualTo("소유자");
    json.extractingPath("$.permissions").asArray().hasSize(Permission.values().length);
    json.extractingPath("$.factors").asArray().containsExactly("oauth2");
  }

  @Test
  void meShowsOnlyThePermissionsLinkedToTheRole() {
    var operator = logins.createOperator("operator");
    jdbc.update(
        "insert into app.role_permissions (role_code, permission) values ('operator', 'place.read')"
            + " on conflict do nothing");
    Cookie session = logins.login(mvc, operator);

    assertThat(mvc.get().uri("/api/v1/admin/me").cookie(session))
        .bodyJson()
        .extractingPath("$.permissions")
        .asArray()
        .contains("place.read")
        .doesNotContain("admin.manage");
  }

  @Test
  void revokedOperatorLosesTheSessionOnTheNextRequest() {
    var operator = logins.createOperator("operator");
    Cookie session = logins.login(mvc, operator);
    jdbc.update("update app.admins set ends_at = now() where user_id = ?", operator.userId());

    assertThat(mvc.get().uri("/api/v1/admin/me").cookie(session))
        .hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(sessionRowExists(session)).isFalse();
  }

  @Test
  void sessionExpiresAfterThirtyIdleMinutes() {
    Cookie session = logins.login(mvc, logins.createOperator("operator"));

    assertThat(
            jdbc.queryForObject(
                "select max_inactive_interval from auth.spring_session where session_id = ?",
                Integer.class,
                OperatorLogins.sessionId(session)))
        .isEqualTo((int) Duration.ofMinutes(30).toSeconds());
  }

  @Test
  void sessionEndsTwelveHoursAfterLoginEvenWhenActive() {
    Cookie session = logins.login(mvc, logins.createOperator("operator"));
    setAuthenticatedAt(
        sessions,
        OperatorLogins.sessionId(session),
        Instant.now().minus(Duration.ofHours(12)).minusSeconds(1));

    assertThat(mvc.get().uri("/api/v1/admin/me").cookie(session))
        .hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(sessionRowExists(session)).isFalse();
  }

  @Test
  void sessionWithinTwelveHoursStays() {
    Cookie session = logins.login(mvc, logins.createOperator("operator"));
    setAuthenticatedAt(
        sessions, OperatorLogins.sessionId(session), Instant.now().minus(Duration.ofHours(11)));

    assertThat(mvc.get().uri("/api/v1/admin/me").cookie(session)).hasStatusOk();
  }

  @Test
  void csrfTokenNeedsLogin() {
    assertThat(mvc.get().uri("/api/v1/csrf"))
        .hasStatus(HttpStatus.UNAUTHORIZED)
        .doesNotContainHeader("Set-Cookie");
  }

  @Test
  void csrfTokenIsIssuedForTheSession() {
    Cookie session = logins.login(mvc, logins.createOperator("operator"));

    var result = mvc.get().uri("/api/v1/csrf").cookie(session).exchange();

    assertThat(result).hasStatusOk().hasHeader("Cache-Control", "no-store");
    assertThat(result).bodyJson().extractingPath("$.headerName").isEqualTo("X-XSRF-TOKEN");
    assertThat(result).bodyJson().extractingPath("$.token").asString().isNotBlank();
  }

  @Test
  void logoutWithoutCsrfTokenIsRejected() {
    Cookie session = logins.login(mvc, logins.createOperator("operator"));

    var result = mvc.post().uri("/api/logout").cookie(session).exchange();

    assertThat(result)
        .hasStatus(HttpStatus.FORBIDDEN)
        .hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("CSRF_INVALID");
    assertThat(mvc.get().uri("/api/v1/admin/me").cookie(session)).hasStatusOk();
  }

  @Test
  void logoutEndsTheServerSession() throws Exception {
    Cookie session = logins.login(mvc, logins.createOperator("operator"));
    String token =
        mvc.get().uri("/api/v1/csrf").cookie(session).exchange().getResponse().getContentAsString();
    token = token.replaceAll(".*\"token\"\\s*:\\s*\"([^\"]+)\".*", "$1");

    var result =
        mvc.post().uri("/api/logout").cookie(session).header("X-XSRF-TOKEN", token).exchange();

    assertThat(result).hasStatus(HttpStatus.NO_CONTENT);
    assertThat(result.getResponse().getHeader("Set-Cookie"))
        .startsWith(OperatorLogins.SESSION_COOKIE + "=;")
        .contains("Max-Age=0");
    assertThat(sessionRowExists(session)).isFalse();
    assertThat(mvc.get().uri("/api/v1/admin/me").cookie(session))
        .hasStatus(HttpStatus.UNAUTHORIZED);
  }

  private static <S extends Session> void setAuthenticatedAt(
      FindByIndexNameSessionRepository<S> repository, String sessionId, Instant authenticatedAt) {
    S stored = repository.findById(sessionId);
    stored.setAttribute(AbsoluteSessionTimeoutFilter.AUTHENTICATED_AT, authenticatedAt);
    repository.save(stored);
  }

  private boolean sessionRowExists(Cookie session) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists (select 1 from auth.spring_session where session_id = ?)",
            Boolean.class,
            OperatorLogins.sessionId(session)));
  }
}
