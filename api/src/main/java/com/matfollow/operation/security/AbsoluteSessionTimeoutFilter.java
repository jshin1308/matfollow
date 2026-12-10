package com.matfollow.operation.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 로그인한 지 정한 시간(12시간)이 지난 세션을 쓰고 있어도 끝낸다(POL-AUTH-02, F-14 6번). 유휴 만료(30분)는 Spring Session이 한다.
 *
 * <p>OWASP Session Management Cheat Sheet의 "Absolute Timeout": 로그인 시각을 서버 세션에 두고 요청마다 비교한다. 세션을 읽기
 * 전에 돌아서, 끝난 세션의 요청은 로그인하지 않은 요청으로 이어진다.
 */
class AbsoluteSessionTimeoutFilter extends OncePerRequestFilter {

  /** 로그인 성공 때 적는 세션 속성(값은 {@link Instant}). */
  static final String AUTHENTICATED_AT = "matfollow.authenticatedAt";

  private static final Logger log = LoggerFactory.getLogger(AbsoluteSessionTimeoutFilter.class);

  private final Duration absoluteTimeout;
  private final Clock clock;

  AbsoluteSessionTimeoutFilter(Duration absoluteTimeout, Clock clock) {
    this.absoluteTimeout = absoluteTimeout;
    this.clock = clock;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    HttpSession session = request.getSession(false);
    if (session != null
        && session.getAttribute(AUTHENTICATED_AT) instanceof Instant authenticatedAt
        && !clock.instant().isBefore(authenticatedAt.plus(absoluteTimeout))) {
      log.info("로그인한 지 {}가 지나 세션을 끝냈습니다", absoluteTimeout);
      session.invalidate();
    }
    chain.doFilter(request, response);
  }
}
