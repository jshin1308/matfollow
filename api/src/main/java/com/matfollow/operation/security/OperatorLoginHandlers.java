package com.matfollow.operation.security;

import com.matfollow.operation.application.OperatorAccountService;
import com.matfollow.shared.web.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.RedirectStrategy;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

/**
 * 소셜 로그인의 끝: 성공하면 로그인 기록을 남기고 관리자 화면으로, 실패하면 로그인 화면으로 보낸다(F-14 3·4번).
 *
 * <p>화면 주소는 상대 경로라 브라우저가 지금 주소(www 또는 미리보기 주소) 기준으로 연다.
 */
class OperatorLoginHandlers implements AuthenticationSuccessHandler, AuthenticationFailureHandler {

  static final String ADMIN_HOME = "/admin";
  static final String LOGIN_PAGE = "/admin/login";

  private static final Logger log = LoggerFactory.getLogger(OperatorLoginHandlers.class);

  private final OperatorAccountService accounts;
  private final ClientIpResolver clientIps;
  private final Clock clock;
  private final RedirectStrategy redirects = new DefaultRedirectStrategy();

  OperatorLoginHandlers(OperatorAccountService accounts, ClientIpResolver clientIps, Clock clock) {
    this.accounts = accounts;
    this.clientIps = clientIps;
    this.clock = clock;
  }

  @Override
  public void onAuthenticationSuccess(
      HttpServletRequest request, HttpServletResponse response, Authentication authentication)
      throws IOException {
    OperatorPrincipal principal = (OperatorPrincipal) authentication.getPrincipal();
    var clientIp = clientIps.resolve(request);
    if (clientIp.isEmpty()) {
      // 접속기록에는 IP가 있어야 한다(F-16). 앞단 설정이 틀린 것이므로 로그인을 끝내고 알린다.
      log.error("클라이언트 IP를 읽지 못해 운영자 로그인을 취소했습니다. matfollow.client-ip.source 설정을 확인하세요");
      endSession(request);
      redirects.sendRedirect(request, response, LOGIN_PAGE + "?error=login_failed");
      return;
    }
    accounts.recordLogin(
        principal.identityId(), principal.userId(), principal.publicId(), clientIp.get());
    request
        .getSession()
        .setAttribute(AbsoluteSessionTimeoutFilter.AUTHENTICATED_AT, clock.instant());
    redirects.sendRedirect(request, response, ADMIN_HOME);
  }

  @Override
  public void onAuthenticationFailure(
      HttpServletRequest request, HttpServletResponse response, AuthenticationException exception)
      throws IOException {
    String code =
        (exception instanceof OAuth2AuthenticationException oauth2)
            ? oauth2.getError().getErrorCode()
            : "";
    String error =
        switch (code) {
          case OperatorOidcUserService.NOT_REGISTERED -> "not_registered";
          case OperatorOidcUserService.INVITATION_INVALID -> "invitation_invalid";
          default -> {
            log.warn("운영자 로그인 실패: {}", exception.getMessage());
            yield "login_failed";
          }
        };
    redirects.sendRedirect(request, response, LOGIN_PAGE + "?error=" + error);
  }

  private static void endSession(HttpServletRequest request) {
    SecurityContextHolder.getContextHolderStrategy().clearContext();
    HttpSession session = request.getSession(false);
    if (session != null) {
      session.invalidate();
    }
  }
}
