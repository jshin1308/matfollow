package com.matfollow.shared.web;

import java.util.regex.Pattern;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerTypePredicate;
import org.springframework.web.servlet.config.annotation.ApiVersionConfigurer;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * API 경로와 버전 규약(API 명세서 1·2장).
 *
 * <ul>
 *   <li>앱의 모든 {@code @RestController}는 {@code /api/{version}} 아래에 놓인다. 컨트롤러는 그 뒤 경로만 적는다.
 *   <li>버전은 경로의 두 번째 조각({@code v1})에서 Spring Framework 7 API 버전 기능으로 읽는다. {@code /api/v숫자/}로 시작하지
 *       않는 경로(Spring Security의 로그인 경로, Actuator)는 버전을 읽지 않는다.
 *   <li>지원 버전은 {@code 1}. 다른 버전은 400 {@code UNSUPPORTED_API_VERSION}.
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
public class ApiWebConfiguration implements WebMvcConfigurer {

  static final String API_PREFIX = "/api/{version}";
  static final String SUPPORTED_VERSION = "1";

  private static final Pattern VERSIONED_PATH = Pattern.compile("^/api/v\\d+(/.*)?$");

  @Override
  public void configurePathMatch(PathMatchConfigurer configurer) {
    configurer.addPathPrefix(
        API_PREFIX,
        HandlerTypePredicate.forBasePackage("com.matfollow")
            .and(HandlerTypePredicate.forAnnotation(RestController.class)));
  }

  @Override
  public void configureApiVersioning(ApiVersionConfigurer configurer) {
    configurer
        .usePathSegment(
            1, path -> VERSIONED_PATH.matcher(path.pathWithinApplication().value()).matches())
        .addSupportedVersions(SUPPORTED_VERSION)
        .detectSupportedVersions(false);
  }
}
