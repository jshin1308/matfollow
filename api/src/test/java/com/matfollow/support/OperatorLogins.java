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
    MvcTestResult result = mvc.get().uri("/api/oauth2/authorization/kakao").exchange();
    assertThat(result).hasStatus(HttpStatus.FOUND);
    String location = result.getResponse().getRedirectedUrl();
    Map<String, String> query =
        UriComponentsBuilder.fromUriString(location).build().getQueryParams().toSingleValueMap();
    return new Started(result, result.getResponse().getCookie(SESSION_COOKIE), query);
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
