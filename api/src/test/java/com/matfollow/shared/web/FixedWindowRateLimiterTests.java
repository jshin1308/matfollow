package com.matfollow.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.shared.web.FixedWindowRateLimiter.Decision;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/** IP별 요청 제한의 셈(TC-AUTH-012). 시계를 직접 움직여 창의 시작·끝을 확인한다. */
class FixedWindowRateLimiterTests {

  static final class MutableClock extends Clock {
    private Instant now = Instant.parse("2026-12-11T00:00:00Z");

    void advance(Duration duration) {
      now = now.plus(duration);
    }

    @Override
    public Instant instant() {
      return now;
    }

    @Override
    public ZoneOffset getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      return this;
    }
  }

  final MutableClock clock = new MutableClock();

  FixedWindowRateLimiter limiter(int maxRequests, int maxKeys) {
    return new FixedWindowRateLimiter(maxRequests, Duration.ofMinutes(1), maxKeys, clock);
  }

  @Test
  void allowsUpToTheLimitAndThenTellsWhenToRetry() {
    var limiter = limiter(3, 100);

    assertThat(limiter.acquire("a").allowed()).isTrue();
    assertThat(limiter.acquire("a").allowed()).isTrue();
    clock.advance(Duration.ofSeconds(20));
    assertThat(limiter.acquire("a").allowed()).isTrue();

    Decision denied = limiter.acquire("a");
    assertThat(denied.allowed()).isFalse();
    assertThat(denied.retryAfterSeconds()).isEqualTo(40);
  }

  @Test
  void retryAfterRoundsUpToAWholeSecond() {
    var limiter = limiter(1, 100);
    limiter.acquire("a");
    clock.advance(Duration.ofMillis(59_500));

    assertThat(limiter.acquire("a").retryAfterSeconds()).isEqualTo(1);
  }

  @Test
  void aNewWindowStartsAfterTheOldOneEnds() {
    var limiter = limiter(1, 100);
    limiter.acquire("a");
    assertThat(limiter.acquire("a").allowed()).isFalse();

    clock.advance(Duration.ofMinutes(1));

    assertThat(limiter.acquire("a").allowed()).isTrue();
  }

  @Test
  void eachKeyHasItsOwnCount() {
    var limiter = limiter(1, 100);
    limiter.acquire("a");

    assertThat(limiter.acquire("a").allowed()).isFalse();
    assertThat(limiter.acquire("b").allowed()).isTrue();
  }

  @Test
  void aFullTableRefusesNewKeysUntilOldWindowsEnd() {
    var limiter = limiter(5, 2);
    limiter.acquire("a");
    limiter.acquire("b");

    // 메모리를 끝없이 쓰지 않도록 키 수에 한도를 둔다. 넘치면 새 키는 막는다(로그인은 막는 쪽이 안전하다).
    assertThat(limiter.acquire("c").allowed()).isFalse();
    assertThat(limiter.acquire("a").allowed()).isTrue();

    clock.advance(Duration.ofMinutes(1));

    assertThat(limiter.acquire("c").allowed()).isTrue();
    assertThat(limiter.size()).isEqualTo(1);
  }
}
