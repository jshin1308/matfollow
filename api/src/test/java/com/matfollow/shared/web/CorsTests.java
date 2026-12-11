package com.matfollow.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * CORS를 열지 않는다(TC-SEC-008, NFR-SEC-05). 화면은 같은 출처의 `/api` 프록시로만 부르므로 어떤 출처에도 CORS 허용 헤더를 주지 않는다.
 * 브라우저는 허용 헤더가 없으면 다른 출처의 응답을 스크립트에 넘기지 않는다(Fetch Standard, CORS check).
 */
@ApiTest
class CorsTests {

  static final String OTHER_ORIGIN = "https://evil.example";

  @Autowired MockMvcTester mvc;

  static void assertNoCorsHeaders(MvcTestResult result) {
    var response = result.getResponse();
    assertThat(response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)).isNull();
    assertThat(response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS)).isNull();
    assertThat(response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS)).isNull();
    assertThat(response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS)).isNull();
  }

  @Test
  void preflightFromAnotherOriginGetsNoAllowHeaders() {
    for (String path : new String[] {"/api/v1/site-settings", "/api/v1/admin/me", "/api/logout"}) {
      assertNoCorsHeaders(
          mvc.options()
              .uri(path)
              .header(HttpHeaders.ORIGIN, OTHER_ORIGIN)
              .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
              .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type, x-xsrf-token")
              .exchange());
    }
  }

  @Test
  void simpleRequestFromAnotherOriginGetsNoAllowHeaders() {
    assertNoCorsHeaders(
        mvc.get().uri("/api/v1/site-settings").header(HttpHeaders.ORIGIN, OTHER_ORIGIN).exchange());
  }

  @Test
  void evenTheWebOriginGetsNoAllowHeadersBecauseTheWebUsesTheSameOriginProxy() {
    assertNoCorsHeaders(
        mvc.options()
            .uri("/api/v1/site-settings")
            .header(HttpHeaders.ORIGIN, "http://localhost:3000")
            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
            .exchange());
  }
}
