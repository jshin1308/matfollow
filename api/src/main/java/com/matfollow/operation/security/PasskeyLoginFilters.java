package com.matfollow.operation.security;

import com.matfollow.operation.application.OperatorAccountService;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.webauthn.authentication.PublicKeyCredentialRequestOptionsFilter;
import org.springframework.security.web.webauthn.authentication.WebAuthnAuthenticationFilter;
import org.springframework.security.web.webauthn.authentication.WebAuthnAuthenticationProvider;
import org.springframework.security.web.webauthn.management.WebAuthnRelyingPartyOperations;

/**
 * 패스키 인증(2단계) 필터(결정 기록 0020). Spring Security의 WebAuthn 필터를 그대로 쓰고 경로만 {@code /api} 아래로 옮긴다.
 *
 * <p>{@code http.webAuthn()}은 경로를 바꿀 수 없어(Spring Security 7.2 {@code WebAuthnConfigurer}) 필터를 직접
 * 만든다. 인증 필터는 Spring Security 7의 다요소 병합({@code setMfaEnabled})으로 1단계 인증의 요소를 이어받는다.
 *
 * <ul>
 *   <li>{@code POST /api/webauthn/authenticate/options}: 인증 옵션(챌린지)을 세션에 두고 준다.
 *   <li>{@code POST /api/login/webauthn}: 서명을 확인하고 세션을 두 요소로 올린다. 성공 204, 실패 401 {@code
 *       PASSKEY_REJECTED}.
 * </ul>
 */
final class PasskeyLoginFilters {

  static final String OPTIONS_PATH = "/api/webauthn/authenticate/options";
  static final String LOGIN_PATH = "/api/login/webauthn";

  private PasskeyLoginFilters() {}

  static PublicKeyCredentialRequestOptionsFilter options(WebAuthnRelyingPartyOperations rp) {
    var filter = new PublicKeyCredentialRequestOptionsFilter(rp);
    filter.setRequestMatcher(post(OPTIONS_PATH));
    return filter;
  }

  static WebAuthnAuthenticationFilter login(
      WebAuthnRelyingPartyOperations rp,
      OperatorAccountService accounts,
      SessionAuthenticationStrategy sessionStrategy,
      ProblemResponses problems) {
    var filter = new WebAuthnAuthenticationFilter();
    filter.setRequiresAuthenticationRequestMatcher(post(LOGIN_PATH));
    filter.setAuthenticationManager(
        sameOperator(
            new WebAuthnAuthenticationProvider(rp, username -> activeOperator(accounts, username)),
            SecurityContextHolder.getContextHolderStrategy()));
    filter.setMfaEnabled(true);
    // 권한이 바뀌므로 세션 번호와 CSRF 토큰을 새로 만든다(OWASP Session Management, 세션 고정 방지).
    filter.setSessionAuthenticationStrategy(sessionStrategy);
    filter.setAuthenticationSuccessHandler(
        (request, response, authentication) -> response.setStatus(HttpStatus.NO_CONTENT.value()));
    filter.setAuthenticationFailureHandler(problems::passkeyRejected);
    return filter;
  }

  /**
   * 패스키는 1단계로 로그인한 운영자 본인의 것이어야 한다. 인증 옵션은 그 운영자의 패스키만 허용하지만, 등록한 패스키가 없으면 허용 목록이 비어 다른 운영자의 패스키도
   * 서명을 통과할 수 있다. 그때 세션이 다른 운영자로 바뀌지 않도록 여기서 거부한다.
   */
  static AuthenticationManager sameOperator(
      AuthenticationProvider provider, SecurityContextHolderStrategy contexts) {
    return token -> {
      Authentication current = contexts.getContext().getAuthentication();
      Authentication result = provider.authenticate(token);
      if (current == null || result == null || !current.getName().equals(result.getName())) {
        throw new BadCredentialsException("1단계로 로그인한 운영자의 패스키가 아닙니다");
      }
      return result;
    };
  }

  /** 패스키 사용자 이름은 운영자 회원 id다. 활성 운영자가 아니면 인증하지 않는다(FR-AUTH-04). */
  private static UserDetails activeOperator(OperatorAccountService accounts, String username) {
    UUID userId;
    try {
      userId = UUID.fromString(username);
    } catch (IllegalArgumentException ex) {
      throw new UsernameNotFoundException("운영자가 아닙니다", ex);
    }
    if (accounts.findActiveOperator(userId).isEmpty()) {
      throw new UsernameNotFoundException("활성 운영자가 아닙니다");
    }
    // 비밀번호는 쓰지 않는다. 권한은 요청마다 DB에서 읽는다(ActiveOperatorFilter).
    return User.withUsername(username).password("").authorities(List.of()).build();
  }

  private static PathPatternRequestMatcher post(String path) {
    return PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, path);
  }
}
