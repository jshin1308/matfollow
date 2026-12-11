package com.matfollow.operation.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * 로그인 요청의 IP별 제한(TC-AUTH-012, 결정 기록 0028). 한도를 3으로 낮춘 별도 컨텍스트에서 시험한다. 다른 시험과 겹치지 않도록 시험마다 다른 IP(문서용
 * 주소 203.0.113.0/24)를 쓴다.
 */
@ApiTest
@TestPropertySource(properties = "matfollow.login.rate-limit.max-requests=3")
class LoginRateLimitTests {

  @Autowired MockMvcTester mvc;

  static Function<MockMvcRequestBuilder, MockMvcRequestBuilder> from(String ip) {
    return builder ->
        builder.with(request -> {
          request.setRemoteAddr(ip);
          return request;
        });
  }

  MvcTestResult startSocialLogin(String ip) {
    return from(ip).apply(mvc.get().uri("/api/oauth2/authorization/kakao")).exchange();
  }

  @Test
  void loginRequestsBeyondTheLimitGet429WithRetryAfter() {
    String ip = "203.0.113.10";
    for (int i = 0; i < 3; i++) {
      assertThat(startSocialLogin(ip)).hasStatus(HttpStatus.FOUND);
    }

    MvcTestResult limited = startSocialLogin(ip);

    assertThat(limited).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
    assertThat(Integer.parseInt(limited.getResponse().getHeader(HttpHeaders.RETRY_AFTER)))
        .isBetween(1, 60);
    assertThat(limited.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
    assertThat(limited).bodyJson().extractingPath("$.code").isEqualTo("RATE_LIMITED");
  }

  @Test
  void anotherIpIsNotAffected() {
    for (int i = 0; i < 4; i++) {
      startSocialLogin("203.0.113.11");
    }

    assertThat(startSocialLogin("203.0.113.12")).hasStatus(HttpStatus.FOUND);
  }

  @Test
  void everyLoginPathSharesTheSameCount() {
    String ip = "203.0.113.13";
    assertThat(
            from(ip).apply(mvc.get().uri("/api/login/oauth2/code/kakao?code=x&state=y")).exchange())
        .hasStatus(HttpStatus.FOUND);
    assertThat(
            from(ip)
                .apply(mvc.post().uri("/api/webauthn/authenticate/options"))
                .exchange()
                .getResponse()
                .getStatus())
        .isNotEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
    assertThat(
            from(ip)
                .apply(
                    mvc.post()
                        .uri("/api/v1/admin-invitations:claim")
                        .header(HttpHeaders.ORIGIN, "http://localhost:3000")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + "A".repeat(43) + "\"}"))
                .exchange())
        .hasStatus(HttpStatus.BAD_REQUEST);

    assertThat(from(ip).apply(mvc.post().uri("/api/login/webauthn")).exchange())
        .hasStatus(HttpStatus.TOO_MANY_REQUESTS);
  }

  @Test
  void otherApisAreNotLimited() {
    String ip = "203.0.113.14";
    for (int i = 0; i < 5; i++) {
      assertThat(from(ip).apply(mvc.get().uri("/api/v1/site-settings")).exchange()).hasStatusOk();
    }
  }
}
