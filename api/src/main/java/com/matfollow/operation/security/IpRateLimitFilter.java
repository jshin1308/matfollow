package com.matfollow.operation.security;

import com.matfollow.shared.web.ClientIpResolver;
import com.matfollow.shared.web.FixedWindowRateLimiter;
import com.matfollow.shared.web.FixedWindowRateLimiter.Decision;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * IP별 요청 제한(API 명세서 6장 {@code RATE_LIMITED}). 정해진 경로에 온 요청을 IP마다 세어 한도를 넘으면 429와 {@code
 * Retry-After}(초)로 답한다. 인증·CSRF 확인보다 먼저 돈다. 로그인 경로(TC-AUTH-012, 결정 기록 0026)와 로그인 없는 쓰기(F-11 2단계)에
 * 따로 하나씩 둔다.
 *
 * <p>IP는 {@link ClientIpResolver} 한 곳에서만 읽는다(결정 기록 0013). 읽지 못한 요청은 한 묶음({@code unknown})으로 함께 센다.
 * IP는 메모리에서만 세고 저장하거나 로그에 남기지 않는다.
 */
final class IpRateLimitFilter extends OncePerRequestFilter {

  private static final Logger log = LoggerFactory.getLogger(IpRateLimitFilter.class);
  private static final String UNKNOWN = "unknown";

  private final String label;
  private final RequestMatcher paths;
  private final FixedWindowRateLimiter limiter;
  private final ClientIpResolver clientIps;
  private final ProblemResponses problems;

  IpRateLimitFilter(
      String label,
      RequestMatcher paths,
      FixedWindowRateLimiter limiter,
      ClientIpResolver clientIps,
      ProblemResponses problems) {
    this.label = label;
    this.paths = paths;
    this.limiter = limiter;
    this.clientIps = clientIps;
    this.problems = problems;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return !paths.matches(request);
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String key = clientIps.resolve(request).map(ClientIpResolver::rateLimitKey).orElse(UNKNOWN);
    Decision decision = limiter.acquire(key);
    if (decision.allowed()) {
      chain.doFilter(request, response);
      return;
    }
    log.warn("{} 요청 제한: {} {}", label, request.getMethod(), request.getRequestURI());
    response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(decision.retryAfterSeconds()));
    problems.rateLimited(request, response);
  }
}
