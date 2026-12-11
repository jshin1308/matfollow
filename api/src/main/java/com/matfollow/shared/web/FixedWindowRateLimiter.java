package com.matfollow.shared.web;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 서버 메모리의 고정 창 요청 제한(상세 설계서 "IP별 1분 요청 제한, 서버 메모리, IP 저장 안 함"). 키마다 창이 시작된 때와 요청 수를 세고, 창이 끝나면 다시
 * 센다. 인스턴스마다 따로 세므로 여러 대로 늘리면 실제 한도는 대수만큼 커진다.
 *
 * <p>메모리를 끝없이 쓰지 않도록 키 수에 한도({@code maxKeys})를 둔다. 표가 차면 끝난 창을 지우고, 그래도 차 있으면 새 키를 막는다. 동시 요청에서는
 * 한도를 조금 넘을 수 있다(대략의 상한).
 */
public final class FixedWindowRateLimiter {

  private final int maxRequests;
  private final Duration window;
  private final int maxKeys;
  private final Clock clock;
  private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

  /**
   * @param maxRequests 창 하나에서 받을 요청 수
   * @param window 창의 길이
   * @param maxKeys 동시에 셀 키 수의 한도
   * @param clock 시계(시험에서 바꾼다)
   */
  public FixedWindowRateLimiter(int maxRequests, Duration window, int maxKeys, Clock clock) {
    if (maxRequests < 1 || maxKeys < 1 || window.isNegative() || window.isZero()) {
      throw new IllegalArgumentException("요청 제한 값은 1 이상이어야 합니다.");
    }
    this.maxRequests = maxRequests;
    this.window = window;
    this.maxKeys = maxKeys;
    this.clock = clock;
  }

  /** 요청 하나를 센다. 한도 안이면 받고, 넘으면 다음 창까지 남은 초(올림)를 알려 준다. */
  public Decision acquire(String key) {
    Instant now = clock.instant();
    if (!windows.containsKey(key) && windows.size() >= maxKeys) {
      windows.values().removeIf(existing -> existing.endsAt(window).compareTo(now) <= 0);
      if (windows.size() >= maxKeys) {
        return new Decision(false, secondsUntil(now, oldestEnd()));
      }
    }
    Window counted =
        windows.compute(
            key,
            (ignored, existing) ->
                (existing == null || existing.endsAt(window).compareTo(now) <= 0)
                    ? new Window(now, 1)
                    : new Window(existing.startedAt(), existing.count() + 1));
    if (counted.count() <= maxRequests) {
      return new Decision(true, 0);
    }
    return new Decision(false, secondsUntil(now, counted.endsAt(window)));
  }

  /** 지금 세고 있는 키 수(시험용). */
  int size() {
    return windows.size();
  }

  private Instant oldestEnd() {
    return windows.values().stream()
        .map(existing -> existing.endsAt(window))
        .min(Instant::compareTo)
        .orElse(clock.instant().plus(window));
  }

  private static long secondsUntil(Instant now, Instant end) {
    long millis = Math.max(0, Duration.between(now, end).toMillis());
    return Math.max(1, (millis + 999) / 1000);
  }

  private record Window(Instant startedAt, int count) {
    Instant endsAt(Duration length) {
      return startedAt.plus(length);
    }
  }

  /**
   * 요청 제한 판단.
   *
   * @param allowed 받는지
   * @param retryAfterSeconds 막았을 때 다시 시도할 때까지의 초({@code Retry-After}). 받으면 0
   */
  public record Decision(boolean allowed, long retryAfterSeconds) {}
}
