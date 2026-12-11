package com.matfollow.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.io.UnsupportedEncodingException;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;

/** 운영 API 시험 도우미: 두 요소를 거친 세션으로 CSRF 토큰과 {@code If-Match}를 붙여 부른다. */
public final class AdminApi {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final MockMvcTester mvc;
  private final Cookie session;
  private final String csrf;

  public AdminApi(MockMvcTester mvc, Cookie session) {
    this.mvc = mvc;
    this.session = session;
    this.csrf = OperatorLogins.csrfToken(mvc, session);
  }

  /** 소유자 한 명을 만들고 두 요소로 로그인한 도우미. */
  public static AdminApi owner(MockMvcTester mvc, OperatorLogins logins) {
    return new AdminApi(mvc, logins.twoFactorLogin(mvc, logins.createOperator("owner")));
  }

  public MvcTestResult get(String uri) {
    return mvc.get().uri(uri).cookie(session).exchange();
  }

  public MvcTestResult post(String uri, @Nullable Object body) {
    return send(HttpMethod.POST, uri, body, null, MediaType.APPLICATION_JSON);
  }

  public MvcTestResult post(String uri, @Nullable Object body, @Nullable String ifMatch) {
    return send(HttpMethod.POST, uri, body, ifMatch, MediaType.APPLICATION_JSON);
  }

  public MvcTestResult put(String uri, Object body, @Nullable String ifMatch) {
    return send(HttpMethod.PUT, uri, body, ifMatch, MediaType.APPLICATION_JSON);
  }

  public MvcTestResult patch(String uri, Object body, @Nullable String ifMatch) {
    return send(
        HttpMethod.PATCH,
        uri,
        body,
        ifMatch,
        MediaType.parseMediaType("application/merge-patch+json"));
  }

  public MvcTestResult delete(String uri, @Nullable String ifMatch) {
    return send(HttpMethod.DELETE, uri, null, ifMatch, MediaType.APPLICATION_JSON);
  }

  /** {@code multipart/form-data}로 파일 하나를 올린다. */
  public MvcTestResult upload(String uri, org.springframework.mock.web.MockMultipartFile file) {
    return mvc.post()
        .uri(uri)
        .multipart()
        .file(file)
        .cookie(session)
        .header("X-XSRF-TOKEN", csrf)
        .exchange();
  }

  private MvcTestResult send(
      HttpMethod method,
      String uri,
      @Nullable Object body,
      @Nullable String ifMatch,
      MediaType type) {
    var request =
        mvc.method(method).uri(uri).cookie(session).header("X-XSRF-TOKEN", csrf).contentType(type);
    if (ifMatch != null) {
      request = request.header("If-Match", ifMatch);
    }
    if (body != null) {
      request = request.content(body instanceof String s ? s : JSON.writeValueAsString(body));
    }
    return request.exchange();
  }

  /** 응답 본문의 JSON 경로 값. */
  public static <T> T read(MvcTestResult result, String path) {
    return JsonPath.read(body(result), path);
  }

  /** 응답의 ETag 헤더. */
  public static String etag(MvcTestResult result) {
    String etag = result.getResponse().getHeader("ETag");
    assertThat(etag).isNotNull();
    return etag;
  }

  public static String body(MvcTestResult result) {
    try {
      return result.getResponse().getContentAsString();
    } catch (UnsupportedEncodingException ex) {
      throw new IllegalStateException(ex);
    }
  }
}
