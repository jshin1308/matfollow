package com.matfollow.operation.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * 로그인 없이 부르는 API는 여기 적은 것뿐이다(API 명세서 7장 "공개 API만 명시해서 연다"). {@code /api/v1/admin/**}와 {@code
 * /api/v1/csrf} 밖에 새 API를 더하면 이 시험이 실패하므로, 공개해도 되는지 확인하고 목록에 더한다.
 */
@ApiTest
class PublicEndpointInventoryTests {

  /** 공개 API(API 명세서 8장). */
  static final Set<String> PUBLIC_ENDPOINTS =
      Set.of(
          "GET /api/{version}/site-settings",
          "POST /api/{version}/admin-invitations:claim",
          "GET /api/{version}/site-documents/{kind}",
          "GET /api/{version}/common-codes/{group}",
          "GET /api/{version}/map/pins",
          "GET /api/{version}/places/{publicId}",
          "GET /api/{version}/areas/{sigunguCode}",
          "GET /api/{version}/search",
          "GET /api/{version}/seo/sitemap-entries",
          "GET /api/{version}/media/{publicId}",
          "GET /api/{version}/media:lookup",
          "GET /api/{version}/people/{publicId}",
          "POST /api/{version}/inquiries",
          "POST /api/{version}/privacy-verifications",
          "POST /api/{version}/events",
          "POST /api/{version}/client-errors");

  @Autowired
  @Qualifier("requestMappingHandlerMapping")
  RequestMappingHandlerMapping mappings;

  @Test
  void everyEndpointOutsideTheAdminAreaIsListedAsPublic() {
    Set<String> open = new TreeSet<>();
    mappings
        .getHandlerMethods()
        .forEach((info, handler) -> {
          if (!handler.getBeanType().getName().startsWith("com.matfollow.")
              || handler.getBeanType().getName().startsWith("com.matfollow.ApiTestControllers")) {
            return;
          }
          for (String path : info.getPatternValues()) {
            if (SecurityConfiguration.requiresLogin(path)) {
              continue;
            }
            info.getMethodsCondition()
                .getMethods()
                .forEach(method -> open.add(method + " " + path));
          }
        });

    assertThat(open).isEqualTo(new TreeSet<>(PUBLIC_ENDPOINTS));
  }
}
