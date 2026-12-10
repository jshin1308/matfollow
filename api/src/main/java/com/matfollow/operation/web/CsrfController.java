package com.matfollow.operation.web;

import com.matfollow.shared.web.ApiVersions;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 로그인한 화면이 쓰기 요청에 붙일 CSRF 토큰(API 명세서 7장). 토큰은 서버 세션에 있고, 응답 값은 BREACH 공격을 막으려 요청마다 다르게 가린
 * 값이다(Spring Security {@code XorCsrfTokenRequestAttributeHandler}).
 */
@RestController
class CsrfController {

  /** 쓰기 요청에 {@code headerName} 헤더로 {@code token}을 보낸다. */
  record CsrfTokenResponse(String headerName, String token) {}

  @GetMapping(path = "/csrf", version = ApiVersions.V1)
  ResponseEntity<CsrfTokenResponse> csrfToken(HttpServletRequest request) {
    // CsrfFilter가 요청 속성에 둔 토큰. 읽을 때 세션에 저장된다(로그인한 세션에만 닿는 경로).
    CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(new CsrfTokenResponse(token.getHeaderName(), token.getToken()));
  }
}
