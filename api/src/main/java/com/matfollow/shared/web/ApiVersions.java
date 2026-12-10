package com.matfollow.shared.web;

/**
 * 지원하는 API 버전. 컨트롤러 매핑의 {@code version}에 쓴다(예: {@code @GetMapping(path = "/x", version =
 * ApiVersions.V1)}).
 */
public final class ApiVersions {

  /** 경로의 {@code /api/v1}. 문서(OpenAPI)에도 이 글자 그대로 경로에 들어간다. */
  public static final String V1 = "v1";

  private ApiVersions() {}
}
