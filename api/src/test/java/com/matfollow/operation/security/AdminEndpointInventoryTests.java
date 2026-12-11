package com.matfollow.operation.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import com.matfollow.shared.security.RequiresPermission;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * 운영 API마다 필요한 권한이 붙어 있다(API 명세서 7장 권한 시험표, NFR-SEC-03, TC-AUTH-014). 권한 없이 두 요소 세션만으로 부르는 운영 API는
 * 내 정보·내 패스키뿐이다. 새 운영 API에 {@link RequiresPermission}을 빠뜨리면 이 시험이 실패한다.
 */
@ApiTest
class AdminEndpointInventoryTests {

  /** 권한 없이 본인 것만 다루는 운영 API. */
  static final Set<String> SELF_SERVICE =
      Set.of(
          "GET /api/{version}/admin/me",
          "POST /api/{version}/admin/me/passkeys:createOptions",
          "POST /api/{version}/admin/me/passkeys",
          "GET /api/{version}/admin/me/passkeys",
          "DELETE /api/{version}/admin/me/passkeys/{credentialId}");

  @Autowired
  @Qualifier("requestMappingHandlerMapping")
  RequestMappingHandlerMapping mappings;

  @Test
  void everyAdminEndpointNamesAPermissionUnlessItIsSelfService() {
    Set<String> withoutPermission = new TreeSet<>();
    mappings
        .getHandlerMethods()
        .forEach((info, handler) -> {
          if (!handler.getBeanType().getName().startsWith("com.matfollow.")) {
            return;
          }
          boolean named =
              AnnotatedElementUtils.hasAnnotation(handler.getMethod(), RequiresPermission.class);
          for (String path : info.getPatternValues()) {
            if (!path.startsWith("/api/{version}/admin/") && !path.equals("/api/{version}/admin")) {
              continue;
            }
            info.getMethodsCondition()
                .getMethods()
                .forEach(method -> {
                  if (!named) {
                    withoutPermission.add(method + " " + path);
                  }
                });
          }
        });

    assertThat(withoutPermission).isEqualTo(new TreeSet<>(SELF_SERVICE));
  }
}
