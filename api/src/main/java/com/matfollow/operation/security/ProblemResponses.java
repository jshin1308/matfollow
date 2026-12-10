package com.matfollow.operation.security;

import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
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
    ApiException problem =
        (ex instanceof CsrfException)
            ? new ApiException(
                ProblemCode.CSRF_INVALID, "CSRF 토큰이 없거나 맞지 않습니다. GET /api/v1/csrf로 받으세요.")
            : new ApiException(ProblemCode.PERMISSION_DENIED, "이 요청을 할 권한이 없습니다.");
    resolver.resolveException(request, response, null, problem);
  }
}
