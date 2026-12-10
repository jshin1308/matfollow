package com.matfollow.support;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.Cookie;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * 운영자 계정을 시험 DB에 만들고, 가짜 공급자로 실제 로그인 흐름(인가 요청 → 콜백)을 거쳐 세션 쿠키를 받는다.
 *
 * <p>*
 *
 * <p>{@code @ApiTest} 시험이 {@code @Autowired}로 받는다.
 */
@Component
public class OperatorLogins {

  public static final String SESSION_COOKIE = "__session";

  private final JdbcTemplate jdbc;
  private final FakeOidcProvider provider;

  public OperatorLogins(JdbcTemplate jdbc, FakeOidcProvider provider) {
    this.jdbc = jdbc;
    this.provider = provider;
  }

  /** 등록된 운영자 한 명: 회원, 카카오 계정 연결, 활성 관리자 지정. */
  public record Operator(UUID userId, String publicId, String subject) {}

  public Operator createOperator(String roleCode) {
    String publicId = randomPublicId();
    UUID userId =
        jdbc.queryForObject(
            "insert into app.users (public_id, nickname) values (?, ?) returning id",
            UUID.class,
            publicId,
            "운영자 " + publicId.substring(0, 4));
    String subject = "kakao-" + UUID.randomUUID();
    jdbc.update(
        "insert into app.user_identities (user_id, provider, subject) values (?, 'kakao', ?)",
        userId,
        subject);
    jdbc.update(
        "insert into app.admins (user_id, role_code, starts_at) values (?, ?, now() - interval '1 day')",
        userId,
        roleCode);
    return new Operator(userId, publicId, subject);
  }

  /** 로그인 시작: 공급자로 보내는 응답과, 인가 요청을 담은 로그인 전 세션 쿠키. */
  public record Started(MvcTestResult result, Cookie session, Map<String, String> query) {}

  public Started start(MockMvcTester mvc) {
    return start(mvc, null);
  }

  /** 이미 있는 세션(예: 초대를 받은 세션)에서 로그인을 시작한다. */
  public Started start(MockMvcTester mvc, Cookie session) {
    var request = mvc.get().uri("/api/oauth2/authorization/kakao");
    if (session != null) {
      request = request.cookie(session);
    }
    MvcTestResult result = request.exchange();
    assertThat(result).hasStatus(HttpStatus.FOUND);
    String location = result.getResponse().getRedirectedUrl();
    Map<String, String> query =
        UriComponentsBuilder.fromUriString(location).build().getQueryParams().toSingleValueMap();
    Cookie cookie = result.getResponse().getCookie(SESSION_COOKIE);
    return new Started(result, (cookie != null) ? cookie : session, query);
  }

  /** 공급자에서 돌아오는 콜백까지 마친 응답. */
  public MvcTestResult finish(MockMvcTester mvc, Started started, String subject) {
    String code =
        provider.issueCode(
            subject, decode(started.query().get("nonce")), started.query().get("code_challenge"));
    return mvc.get()
        .uri("/api/login/oauth2/code/kakao")
        .queryParam("code", code)
        .queryParam("state", decode(started.query().get("state")))
        .cookie(started.session())
        .exchange();
  }

  /** 로그인을 끝내고 로그인한 세션 쿠키를 돌려준다. */
  public Cookie login(MockMvcTester mvc, Operator operator) {
    MvcTestResult callback = finish(mvc, start(mvc), operator.subject());
    assertThat(callback).hasStatus(HttpStatus.FOUND).hasRedirectedUrl("/admin");
    return callback.getResponse().getCookie(SESSION_COOKIE);
  }

  /** 패스키 화면 출처(로컬 기본 허용 출처). */
  public static final String PASSKEY_ORIGIN = "http://localhost:3000";

  private static final tools.jackson.databind.json.JsonMapper JSON =
      tools.jackson.databind.json.JsonMapper.builder().build();

  /** 소셜 로그인 뒤 첫 패스키를 등록하고 패스키로 인증까지 마친(두 요소) 세션 쿠키를 돌려준다. 운영 API 시험이 쓴다. */
  public Cookie twoFactorLogin(MockMvcTester mvc, Operator operator) {
    Cookie session = login(mvc, operator);
    var passkey = new FakePasskey(PASSKEY_ORIGIN);
    MvcTestResult options = postJson(mvc, session, "/api/v1/admin/me/passkeys:createOptions", null);
    assertThat(options).hasStatusOk();
    MvcTestResult registered =
        postJson(
            mvc,
            session,
            "/api/v1/admin/me/passkeys",
            Map.of("label", "시험", "credential", passkey.register(body(options))));
    assertThat(registered).hasStatus(HttpStatus.CREATED);
    MvcTestResult requestOptions =
        postJson(mvc, session, "/api/webauthn/authenticate/options", null);
    assertThat(requestOptions).hasStatusOk();
    MvcTestResult verified =
        postJson(mvc, session, "/api/login/webauthn", passkey.authenticate(body(requestOptions)));
    assertThat(verified).hasStatus(HttpStatus.NO_CONTENT);
    return verified.getResponse().getCookie(SESSION_COOKIE);
  }

  /** CSRF 토큰을 붙인 JSON POST. */
  public static MvcTestResult postJson(MockMvcTester mvc, Cookie session, String uri, Object body) {
    var request =
        mvc.post()
            .uri(uri)
            .cookie(session)
            .header("X-XSRF-TOKEN", csrfToken(mvc, session))
            .contentType(org.springframework.http.MediaType.APPLICATION_JSON);
    if (body != null) {
      request = request.content(JSON.writeValueAsString(body));
    }
    return request.exchange();
  }

  private static String body(MvcTestResult result) {
    try {
      return result.getResponse().getContentAsString();
    } catch (java.io.UnsupportedEncodingException ex) {
      throw new IllegalStateException(ex);
    }
  }

  /** 이 세션의 CSRF 토큰({@code GET /api/v1/csrf}). 로그인한 쓰기 요청의 {@code X-XSRF-TOKEN} 헤더에 붙인다. */
  public static String csrfToken(MockMvcTester mvc, Cookie session) {
    MvcTestResult result = mvc.get().uri("/api/v1/csrf").cookie(session).exchange();
    assertThat(result).hasStatusOk();
    try {
      return result
          .getResponse()
          .getContentAsString()
          .replaceAll(".*\"token\"\\s*:\\s*\"([^\"]+)\".*", "$1");
    } catch (java.io.UnsupportedEncodingException ex) {
      throw new IllegalStateException(ex);
    }
  }

  /** 세션 쿠키 값(Base64)에서 세션 번호를 꺼낸다(Spring Session DefaultCookieSerializer 형식). */
  public static String sessionId(Cookie cookie) {
    return new String(java.util.Base64.getDecoder().decode(cookie.getValue()));
  }

  private static String decode(String value) {
    return java.net.URLDecoder.decode(value, java.nio.charset.StandardCharsets.UTF_8);
  }

  private static String randomPublicId() {
    String alphabet = "abcdefghijklmnopqrstuvwxyz0123456789";
    var random = ThreadLocalRandom.current();
    var builder = new StringBuilder();
    for (int i = 0; i < 10; i++) {
      builder.append(alphabet.charAt(random.nextInt(alphabet.length())));
    }
    return builder.toString();
  }
}
