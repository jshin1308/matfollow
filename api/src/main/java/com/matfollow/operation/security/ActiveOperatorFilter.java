package com.matfollow.operation.security;

import com.matfollow.operation.application.OperatorAccountService;
import com.matfollow.operation.application.OperatorProfile;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import org.jspecify.annotations.Nullable;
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
    OperatorPrincipal principal = principal(contexts.getContext().getAuthentication());
    if (principal != null) {
      var operator = accounts.findActiveOperator(principal.userId());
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

  static @Nullable OperatorPrincipal principal(@Nullable Authentication authentication) {
    return (authentication != null && authentication.getPrincipal() instanceof OperatorPrincipal p)
        ? p
        : null;
  }
}
