package com.matfollow.operation.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 로그인 없는 쓰기(공개 API의 POST·PUT·PATCH·DELETE)는 CSRF 토큰 대신 요청 출처를 확인한다(API 명세서 7장, OWASP CSRF
 * Prevention Cheat Sheet "Verifying Origin With Standard Headers"·"Fetch Metadata").
 *
 * <ul>
 *   <li>{@code Origin}이 있으면 화면 출처({@code matfollow.web.origins}) 중 하나여야 한다.
 *   <li>{@code Origin}이 없으면 {@code Sec-Fetch-Site: same-origin}일 때만 받는다. 둘 다 없으면 브라우저가 아닌 요청이라 막는다.
 * </ul>
 *
 * <p>맞지 않으면 403 {@code CSRF_INVALID}.
 */
final class PublicWriteOriginFilter extends OncePerRequestFilter {

  private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

  private final RequestMatcher publicApi;
  private final Set<String> origins;
  private final ProblemResponses problems;

  PublicWriteOriginFilter(
      RequestMatcher publicApi, Set<String> origins, ProblemResponses problems) {
    this.publicApi = publicApi;
    this.origins = Set.copyOf(origins);
    this.problems = problems;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return SAFE_METHODS.contains(request.getMethod()) || !publicApi.matches(request);
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    if (allowed(request)) {
      chain.doFilter(request, response);
    } else {
      problems.originRejected(request, response);
    }
  }

  private boolean allowed(HttpServletRequest request) {
    String origin = request.getHeader(HttpHeaders.ORIGIN);
    if (origin != null) {
      return origins.contains(origin);
    }
    return "same-origin".equals(request.getHeader("Sec-Fetch-Site"));
  }
}
