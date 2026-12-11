package com.matfollow.operation.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.operation.persistence.SiteSettingRow;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** 처리 기한(F-24), 본인 확인 토큰(F-12), 행동 로그 검색어 가림(F-18) 규칙. */
class InquiryRulesTests {

  private static final String KEY = "k".repeat(32);

  private static Deadlines deadlines(String holidaysJson) {
    return new Deadlines(
        keys -> List.of(new SiteSettingRow(Deadlines.HOLIDAYS, holidaysJson)),
        JsonMapper.builder().build());
  }

  @Test
  void businessDaysSkipWeekendsAndHolidaysStartingTheNextDay() {
    Deadlines rules = deadlines("{\"2026\": [{\"date\": \"2026-12-25\", \"name\": \"성탄절\"}]}");
    // 2026-12-24(목) 접수: 25일(금)은 공휴일, 26·27일은 주말이라 1영업일은 28일(월).
    assertThat(rules.businessDays(LocalDate.of(2026, 12, 24), 1)).isEqualTo("2026-12-28");
    assertThat(rules.businessDays(LocalDate.of(2026, 12, 24), 3)).isEqualTo("2026-12-30");
  }

  @Test
  void calendarDeadlinesMoveOffNonWorkdays() {
    Deadlines rules = deadlines("{}");
    // 2026-12-10(목) + 10일 = 12-20(일) → 다음 영업일 12-21(월).
    assertThat(rules.calendarDays(LocalDate.of(2026, 12, 10), 10)).isEqualTo("2026-12-21");
    assertThat(rules.calendarDays(LocalDate.of(2026, 12, 11), 10)).isEqualTo("2026-12-21");
  }

  @Test
  void tokensExpireAfterADayAndRejectForgery() {
    Instant start = Instant.parse("2026-12-11T00:00:00Z");
    PrivacyTokens issuer = new PrivacyTokens(KEY, Clock.fixed(start, ZoneOffset.UTC));
    String token = issuer.issue(42);

    assertThat(issuer.verify(token)).hasValue(42);
    assertThat(issuer.verify(token.replaceFirst("^42\\.", "43."))).isEmpty();
    assertThat(new PrivacyTokens("x".repeat(32), Clock.fixed(start, ZoneOffset.UTC)).verify(token))
        .isEmpty();
    assertThat(issuer.verify("garbage")).isEmpty();

    PrivacyTokens later =
        new PrivacyTokens(
            KEY, Clock.fixed(start.plus(Duration.ofHours(24)).plusSeconds(1), ZoneOffset.UTC));
    assertThat(later.verify(token)).isEmpty();
  }

  @Test
  void searchQueriesHideLongNumbers() {
    assertThat(EventService.mask("010-12345678 냉면")).isEqualTo("010-******** 냉면");
    assertThat(EventService.mask("을지로 3가")).isEqualTo("을지로 3가");
  }
}
