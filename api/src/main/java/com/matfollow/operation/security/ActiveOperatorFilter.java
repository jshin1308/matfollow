package com.matfollow.operation.security;

import com.matfollow.operation.application.OperatorAccountService;
import com.matfollow.operation.application.OperatorProfile;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.authentication.AuthenticationTrustResolver;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 로그인한 요청마다 그 사람이 아직 활성 운영자인지 DB에서 확인한다(FR-AUTH-04). 해제·탈퇴했으면 세션을 끝내 로그인하지 않은 요청으로 이어지게 한다. 확인한
 * 운영자는 요청 속성에 두어 같은 요청 안에서 다시 읽지 않는다.
 */
class ActiveOperatorFilter extends OncePerRequestFilter {

  /** 이 요청의 운영자({@link OperatorProfile}). 컨트롤러가 읽는다. */
  static final String CURRENT_OPERATOR = ActiveOperatorFilter.class.getName() + ".operator";

  private static final AuthenticationTrustResolver TRUST = new AuthenticationTrustResolverImpl();

  private final OperatorAccountService accounts;
  private final SecurityContextHolderStrategy contexts =
      SecurityContextHolder.getContextHolderStrategy();

  ActiveOperatorFilter(OperatorAccountService accounts) {
    this.accounts = accounts;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Authentication authentication = contexts.getContext().getAuthentication();
    if (TRUST.isAuthenticated(authentication)) {
      Optional<OperatorProfile> operator =
          operatorId(authentication.getName()).flatMap(accounts::findActiveOperator);
      if (operator.isPresent()) {
        request.setAttribute(CURRENT_OPERATOR, operator.get());
      } else {
        contexts.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) {
          session.invalidate();
        }
      }
    }
    chain.doFilter(request, response);
  }

  /**
   * 로그인한 이름에서 운영자 회원 id를 읽는다. 회원 id가 아니면 빈 값이고, 그 세션은 끝낸다.
   *
   * <p>주체(principal)가 아니라 이름을 본다. 패스키 인증으로 두 요소가 합쳐지면 주체는 패스키 사용자로 바뀌지만, 두 인증 모두 이름은 회원 id다 ({@link
   * OperatorPrincipal#getName()}, 패스키 사용자 이름).
   */
  static Optional<UUID> operatorId(String name) {
    try {
      return Optional.of(UUID.fromString(name));
    } catch (IllegalArgumentException ex) {
      return Optional.empty();
    }
  }
}
