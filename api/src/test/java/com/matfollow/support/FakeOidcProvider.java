package com.matfollow.support;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 시험용 가짜 OpenID Connect 공급자(카카오·Google 대신). 토큰 끝점과 공개 키(JWKS)를 HTTP로 연다. 인가 화면은 API 시험이 직접 {@link
 * #issueCode}로 대신하고, 브라우저 시험(E2E)과 로컬 실행은 {@code /authorize}의 간단한 화면에서 사용자 번호(sub)를 넣어 로그인한다.
 *
 * <p>실제 공급자처럼 인가 코드는 한 번만 쓰이고, PKCE(RFC 7636 S256)와 클라이언트 비밀(client_secret_post)을 확인하며, ID 토큰은
 * RS256으로 서명하고 nonce를 담는다.
 */
public final class FakeOidcProvider implements AutoCloseable {

  public static final String CLIENT_ID = "test-kakao-client";
  public static final String CLIENT_SECRET = "test-kakao-secret";

  private final HttpServer server;
  private final RSAKey key;
  private final Map<String, Grant> grants = new ConcurrentHashMap<>();

  private record Grant(String subject, String nonce, String codeChallenge) {}

  public FakeOidcProvider() {
    try {
      key = new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate();
      server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    } catch (JOSEException | IOException ex) {
      throw new IllegalStateException(ex);
    }
    server.createContext("/authorize", this::authorize);
    server.createContext("/token", this::token);
    server.createContext(
        "/jwks", exchange -> respond(exchange, 200, new JWKSet(key.toPublicJWK()).toString()));
    server.start();
  }

  public String issuer() {
    return "http://127.0.0.1:" + server.getAddress().getPort();
  }

  /** 사용자가 공급자 화면에서 동의를 마친 것으로 치고 인가 코드를 준다. */
  public String issueCode(String subject, String nonce, String codeChallenge) {
    String code = UUID.randomUUID().toString();
    grants.put(code, new Grant(subject, nonce, codeChallenge));
    return code;
  }

  /**
   * 인가 화면. {@code subject}가 없으면 넣는 칸을 보여 주고, 있으면 인가 코드를 만들어 {@code redirect_uri}로 돌려보낸다(RFC 6749
   * 4.1.2). 시험 전용이라 동의 단계는 없다.
   */
  private void authorize(HttpExchange exchange) throws IOException {
    Map<String, String> query = parseForm(String.valueOf(exchange.getRequestURI().getRawQuery()));
    String redirectUri = query.getOrDefault("redirect_uri", "");
    if (!redirectUri.startsWith("http://") && !redirectUri.startsWith("https://")) {
      respond(exchange, 400, "{\"error\":\"invalid_request\"}");
      return;
    }
    String subject = query.get("subject");
    if (subject == null || subject.isBlank()) {
      var hidden = new StringBuilder();
      query.forEach((name, value) ->
          hidden.append(
              "<input type=\"hidden\" name=\"%s\" value=\"%s\">"
                  .formatted(html(name), html(value))));
      byte[] page =
          """
          <!doctype html><html lang="ko"><meta charset="utf-8"><title>가짜 로그인</title>
          <form method="get" action="/authorize">%s
          <label>사용자 번호(sub) <input name="subject" required></label>
          <button type="submit">로그인</button></form></html>
          """
              .formatted(hidden)
              .getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
      exchange.sendResponseHeaders(200, page.length);
      try (var body = exchange.getResponseBody()) {
        body.write(page);
      }
      return;
    }
    String code =
        issueCode(
            subject, query.getOrDefault("nonce", ""), query.getOrDefault("code_challenge", ""));
    String location =
        redirectUri
            + (redirectUri.contains("?") ? "&" : "?")
            + "code="
            + URLEncoder.encode(code, StandardCharsets.UTF_8)
            + "&state="
            + URLEncoder.encode(query.getOrDefault("state", ""), StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Location", location);
    exchange.sendResponseHeaders(302, -1);
    exchange.close();
  }

  private static String html(String value) {
    return value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;");
  }

  private void token(HttpExchange exchange) throws IOException {
    Map<String, String> form =
        parseForm(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
    Grant grant = grants.remove(form.getOrDefault("code", ""));
    boolean clientOk =
        CLIENT_ID.equals(form.get("client_id")) && CLIENT_SECRET.equals(form.get("client_secret"));
    if (!"authorization_code".equals(form.get("grant_type")) || !clientOk || grant == null) {
      respond(exchange, 400, "{\"error\":\"invalid_grant\"}");
      return;
    }
    if (!grant.codeChallenge().equals(s256(form.getOrDefault("code_verifier", "")))) {
      respond(exchange, 400, "{\"error\":\"invalid_grant\",\"error_description\":\"PKCE\"}");
      return;
    }
    respond(
        exchange,
        200,
        """
        {"access_token":"%s","token_type":"bearer","expires_in":3600,"scope":"openid","id_token":"%s"}
        """
            .formatted(UUID.randomUUID(), idToken(grant)));
  }

  private String idToken(Grant grant) {
    Instant now = Instant.now();
    var claims =
        new JWTClaimsSet.Builder()
            .issuer(issuer())
            .subject(grant.subject())
            .audience(CLIENT_ID)
            .issueTime(Date.from(now))
            .expirationTime(Date.from(now.plusSeconds(300)))
            .claim("nonce", grant.nonce())
            .build();
    try {
      var jwt =
          new SignedJWT(
              new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims);
      jwt.sign(new RSASSASigner(key));
      return jwt.serialize();
    } catch (JOSEException ex) {
      throw new IllegalStateException(ex);
    }
  }

  private static String s256(String verifier) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
      return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException(ex);
    }
  }

  private static Map<String, String> parseForm(String body) {
    Map<String, String> form = new HashMap<>();
    for (String pair : body.split("&")) {
      int eq = pair.indexOf('=');
      if (eq > 0) {
        form.put(
            URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8),
            URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
      }
    }
    return form;
  }

  private static void respond(HttpExchange exchange, int status, String json) throws IOException {
    byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "application/json");
    exchange.sendResponseHeaders(status, bytes.length);
    try (var body = exchange.getResponseBody()) {
      body.write(bytes);
    }
  }

  @Override
  public void close() {
    server.stop(0);
  }
}
