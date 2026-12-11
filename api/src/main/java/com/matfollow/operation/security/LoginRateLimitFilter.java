package com.matfollow.operation.security;

import com.matfollow.shared.web.ClientIpResolver;
import com.matfollow.shared.web.FixedWindowRateLimiter;
import com.matfollow.shared.web.FixedWindowRateLimiter.Decision;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.InetAddress;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 로그인 요청의 IP별 제한(TC-AUTH-012, API 명세서 6장 {@code RATE_LIMITED}, 결정 기록 0028). 로그인 경로에 온 요청을 IP마다 세어
 * 한도를 넘으면 429와 {@code Retry-After}(초)로 답한다. 인증·CSRF 확인보다 먼저 돈다.
 *
 * <p>IP는 {@link ClientIpResolver} 한 곳에서만 읽는다(결정 기록 0013). 읽지 못한 요청은 한 묶음({@code unknown})으로 함께 센다.
 * IP는 메모리에서만 세고 저장하거나 로그에 남기지 않는다.
 */
final class LoginRateLimitFilter extends OncePerRequestFilter {

  private static final Logger log = LoggerFactory.getLogger(LoginRateLimitFilter.class);
  private static final String UNKNOWN = "unknown";

  private final RequestMatcher loginPaths;
  private final FixedWindowRateLimiter limiter;
  private final ClientIpResolver clientIps;
  private final ProblemResponses problems;

  LoginRateLimitFilter(
      RequestMatcher loginPaths,
      FixedWindowRateLimiter limiter,
      ClientIpResolver clientIps,
      ProblemResponses problems) {
    this.loginPaths = loginPaths;
    this.limiter = limiter;
    this.clientIps = clientIps;
    this.problems = problems;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return !loginPaths.matches(request);
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String key = clientIps.resolve(request).map(InetAddress::getHostAddress).orElse(UNKNOWN);
    Decision decision = limiter.acquire(key);
    if (decision.allowed()) {
      chain.doFilter(request, response);
      return;
    }
    log.warn("로그인 요청 제한: {} {}", request.getMethod(), request.getRequestURI());
    response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(decision.retryAfterSeconds()));
    problems.rateLimited(request, response);
  }
}
