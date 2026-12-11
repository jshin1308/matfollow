package com.matfollow.operation.security;

import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.security.authorization.FactorAuthorizationDecision;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * 보안 필터의 401·403을 다른 API 오류와 같은 ProblemDetail로 낸다(API 명세서 6장). 필터는 컨트롤러 밖이라, Spring MVC의 예외
 * 처리기({@code ApiExceptionHandler})에 넘겨 같은 형식·헤더({@code Cache-Control: no-store}, traceId)를 쓴다.
 */
class ProblemResponses implements AuthenticationEntryPoint, AccessDeniedHandler {

  private final HandlerExceptionResolver resolver;

  ProblemResponses(HandlerExceptionResolver resolver) {
    this.resolver = resolver;
  }

  @Override
  public void commence(
      HttpServletRequest request, HttpServletResponse response, AuthenticationException ex) {
    resolver.resolveException(
        request,
        response,
        null,
        new ApiException(ProblemCode.AUTHENTICATION_REQUIRED, "로그인이 필요합니다."));
  }

  @Override
  public void handle(
      HttpServletRequest request, HttpServletResponse response, AccessDeniedException ex) {
    resolver.resolveException(request, response, null, problem(ex));
  }

  /** 패스키 인증 실패(서명·출처·챌린지 불일치, 다른 운영자의 패스키, 해제된 운영자). 1단계 세션은 그대로 둔다. */
  void passkeyRejected(
      HttpServletRequest request, HttpServletResponse response, AuthenticationException ex) {
    resolver.resolveException(
        request,
        response,
        null,
        new ApiException(ProblemCode.PASSKEY_REJECTED, "패스키를 확인하지 못했습니다. 다시 시도하세요."));
  }

  /** 로그인 없는 쓰기가 화면 출처가 아닌 곳에서 왔다(API 명세서 7장). */
  void originRejected(HttpServletRequest request, HttpServletResponse response) {
    resolver.resolveException(
        request, response, null, new ApiException(ProblemCode.CSRF_INVALID, "허용하지 않은 출처의 요청입니다."));
  }

  /** 로그인 요청이 IP별 한도를 넘었다(TC-AUTH-012). {@code Retry-After}는 부르는 쪽이 먼저 붙인다. */
  void rateLimited(HttpServletRequest request, HttpServletResponse response) {
    resolver.resolveException(
        request,
        response,
        null,
        new ApiException(ProblemCode.RATE_LIMITED, "로그인 요청이 너무 많습니다. Retry-After초 뒤 다시 시도하세요."));
  }

  private static ApiException problem(AccessDeniedException ex) {
    if (ex instanceof CsrfException) {
      return new ApiException(
          ProblemCode.CSRF_INVALID, "CSRF 토큰이 없거나 맞지 않습니다. GET /api/v1/csrf로 받으세요.");
    }
    // 다요소 규칙(AuthorizationManagerFactories.multiFactor)이 거부하면 결과가 FactorAuthorizationDecision이다.
    if (ex instanceof AuthorizationDeniedException denied
        && denied.getAuthorizationResult() instanceof FactorAuthorizationDecision) {
      return new ApiException(ProblemCode.MFA_REQUIRED, "패스키 인증(2단계)을 마친 세션이 필요합니다.");
    }
    return new ApiException(ProblemCode.PERMISSION_DENIED, "이 요청을 할 권한이 없습니다.");
  }
}
