package com.matfollow.operation.security;

import com.matfollow.operation.application.OperatorAccountService;
import com.matfollow.operation.application.OperatorProfile;
import com.matfollow.shared.security.AdminActor;
import com.matfollow.shared.web.ClientIpResolver;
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
  private final ClientIpResolver clientIps;
  private final SecurityContextHolderStrategy contexts =
      SecurityContextHolder.getContextHolderStrategy();

  ActiveOperatorFilter(OperatorAccountService accounts, ClientIpResolver clientIps) {
    this.accounts = accounts;
    this.clientIps = clientIps;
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
        OperatorProfile profile = operator.get();
        request.setAttribute(CURRENT_OPERATOR, profile);
        // 다른 모듈(가게·콘텐츠)이 쓰는 운영자 정보. IP를 읽지 못하면 앞단 설정 오류라 활동 기록을 남길 수 없으므로 넣지 않는다(쓰는 쪽이 401).
        clientIps
            .resolve(request)
            .ifPresent(ip ->
                request.setAttribute(
                    AdminActor.ATTRIBUTE,
                    new AdminActor(profile.userId(), profile.publicId(), ip)));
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
