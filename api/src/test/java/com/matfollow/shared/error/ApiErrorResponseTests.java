package com.matfollow.shared.error;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** 모든 오류가 RFC 9457 ProblemDetail + 우리 확장(code, traceId, errors)으로 나가는지 확인한다(API 명세서 6장). */
@ApiTest
class ApiErrorResponseTests {

  static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";

  /** 공개 쓰기는 화면 출처에서 와야 한다(API 명세서 7장). 오류 형식 시험은 출처 확인을 통과한 요청으로 한다. */
  static final String ORIGIN = "http://localhost:3000";

  @Autowired MockMvcTester mvc;

  @Test
  void validationErrorsListEveryFieldWithAStableCode() {
    var result =
        mvc.post()
            .uri("/api/v1/test/probes")
            .header("Origin", ORIGIN)
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                """
                {"name": " ", "replyEmail": "not-an-email", "items": [{"name": ""}]}
                """)
            .exchange();

    assertThat(result)
        .hasStatus(HttpStatus.BAD_REQUEST)
        .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
        .hasHeader("Cache-Control", "no-store");
    var json = assertThat(result).bodyJson();
    json.extractingPath("$.code").isEqualTo("VALIDATION_FAILED");
    json.extractingPath("$.type").isEqualTo("https://www.matfollow.com/problems/validation-failed");
    json.extractingPath("$.status").isEqualTo(400);
    json.extractingPath("$.instance").isEqualTo("/api/v1/test/probes");
    json.extractingPath("$.detail").isEqualTo("입력 값 3개가 올바르지 않습니다.");
    json.extractingPath("$.errors[?(@.field == 'name')].code")
        .asArray()
        .containsExactly("REQUIRED");
    json.extractingPath("$.errors[?(@.field == 'replyEmail')].code")
        .asArray()
        .containsExactly("EMAIL");
    json.extractingPath("$.errors[?(@.field == 'items[0].name')].code")
        .asArray()
        .containsExactly("REQUIRED");
  }

  @Test
  void parameterConstraintsAreValidationErrorsToo() {
    var result = mvc.get().uri("/api/v1/test/probes?pageSize=0").exchange();

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    var json = assertThat(result).bodyJson();
    json.extractingPath("$.code").isEqualTo("VALIDATION_FAILED");
    json.extractingPath("$.errors[0].field").isEqualTo("pageSize");
    json.extractingPath("$.errors[0].code").isEqualTo("RANGE");
  }

  @Test
  void brokenJsonIsMalformedRequest() {
    var result =
        mvc.post()
            .uri("/api/v1/test/probes")
            .header("Origin", ORIGIN)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\": ")
            .exchange();

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    var json = assertThat(result).bodyJson();
    json.extractingPath("$.code").isEqualTo("MALFORMED_REQUEST");
    json.doesNotHavePath("$.errors");
  }

  @Test
  void wronglyTypedParameterIsMalformedRequest() {
    assertThat(mvc.get().uri("/api/v1/test/probes?pageSize=abc"))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("MALFORMED_REQUEST");
  }

  @Test
  void unknownPathIsNotFound() {
    assertThat(mvc.get().uri("/api/v1/nothing-here"))
        .hasStatus(HttpStatus.NOT_FOUND)
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("NOT_FOUND");
  }

  @Test
  void pathWithoutVersionIsDeniedByDefault() {
    // 버전 없는 경로는 로그인 경로(Spring Security)만 쓴다. 나머지는 기본 거부(API 명세서 7장).
    assertThat(mvc.get().uri("/api/test/probes"))
        .hasStatus(HttpStatus.UNAUTHORIZED)
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("AUTHENTICATION_REQUIRED");
  }

  @Test
  void accessDeniedInAControllerIsLeftToSpringSecurity() {
    // 로그인하지 않은 요청의 AccessDeniedException은 500이 아니라 401(로그인 필요)이다.
    assertThat(mvc.get().uri("/api/v1/test/denied"))
        .hasStatus(HttpStatus.UNAUTHORIZED)
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("AUTHENTICATION_REQUIRED");
  }

  @Test
  void unsupportedVersionIsRejected() {
    assertThat(mvc.get().uri("/api/v2/test/probes"))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("UNSUPPORTED_API_VERSION");
  }

  @Test
  void wrongMethodIsMethodNotAllowed() {
    assertThat(mvc.delete().uri("/api/v1/test/probes").header("Origin", ORIGIN))
        .hasStatus(HttpStatus.METHOD_NOT_ALLOWED)
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("METHOD_NOT_ALLOWED");
  }

  @Test
  void nonJsonBodyIsUnsupportedMediaType() {
    assertThat(
            mvc.post()
                .uri("/api/v1/test/probes")
                .header("Origin", ORIGIN)
                .contentType(MediaType.TEXT_PLAIN)
                .content("name=x"))
        .hasStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("UNSUPPORTED_MEDIA_TYPE");
  }

  @Test
  void apiExceptionCarriesItsCodeAndDetail() {
    var result = mvc.get().uri("/api/v1/test/conflict").exchange();

    assertThat(result).hasStatus(HttpStatus.CONFLICT);
    var json = assertThat(result).bodyJson();
    json.extractingPath("$.code").isEqualTo("STATE_CONFLICT");
    json.extractingPath("$.detail").isEqualTo("이미 처리된 요청입니다.");
  }

  @Test
  void unexpectedErrorsHideInternals() throws Exception {
    var result = mvc.get().uri("/api/v1/test/failure").exchange();

    assertThat(result).hasStatus(HttpStatus.INTERNAL_SERVER_ERROR);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("INTERNAL");
    assertThat(result.getResponse().getContentAsString())
        .doesNotContain("secret")
        .doesNotContain("select")
        .doesNotContain("IllegalStateException");
  }

  @Test
  void problemCarriesTheRequestTraceId() {
    assertThat(
            mvc.get()
                .uri("/api/v1/nothing-here")
                .header("traceparent", "00-" + TRACE_ID + "-00f067aa0ba902b7-01"))
        .bodyJson()
        .extractingPath("$.traceId")
        .isEqualTo(TRACE_ID);
  }
}
