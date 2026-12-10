package com.matfollow.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * ERD 도구의 smoke-values.sql 중 Phase 1 표를 쓰는 경우를 옮긴 시험. 회원 기능 표를 쓰는 경우(자기 맛팔, 별점 범위, 임시조치 30일 초과, 없는
 * 알림 종류)는 Phase 2 마이그레이션과 함께 옮긴다.
 */
class SmokeValueTests extends DbTestSupport {

  @Test
  void weekdayMustBeIsoOneToSeven() {
    long placeId = place("p000000001");

    assertViolates(
        "place_hours_weekday_check",
        () ->
            jdbc.update(
                "insert into app.place_hours (place_id, weekday, opens_at, closes_at)"
                    + " values (?, 0, '11:00', '21:00')",
                placeId));
  }

  @Test
  void overnightHoursNeedClosesNextDay() {
    long placeId = place("p000000001");
    jdbc.update(
        "insert into app.place_hours (place_id, weekday, opens_at, closes_at, closes_next_day)"
            + " values (?, 2, '18:00', '02:00', true)",
        placeId);

    assertViolates(
        "place_hours_time_check",
        () ->
            jdbc.update(
                "insert into app.place_hours (place_id, weekday, opens_at, closes_at)"
                    + " values (?, 1, '11:00', '02:00')",
                placeId));
  }

  @Test
  void withdrawnUserNeedsWithdrawnAt() {
    assertViolates(
        "users_withdrawn_check",
        () ->
            jdbc.update(
                "insert into app.users (public_id, nickname, status)"
                    + " values ('qqqqq11111', 'x', 'withdrawn')"));
  }

  @Test
  void publicIdIsTenLowercaseLettersOrDigits() {
    assertViolates(
        "users_public_id_check",
        () -> jdbc.update("insert into app.users (public_id, nickname) values ('BAD', 'x')"));
  }

  @Test
  void countryCodeIsUppercaseIso() {
    assertViolates(
        "places_country_code_check",
        () ->
            jdbc.update(
                "insert into app.places (public_id, slug, source, name, address, country_code)"
                    + " values ('p000000002', 'a', 'manual', 'a', 'b', 'kr')"));
  }

  @Test
  void indefiniteHidingNeedsAnExceptionReason() {
    long placeId = place("p000000001");
    UUID approver = user("abcde12345");
    jdbc.update(
        "insert into app.place_restrictions (place_id, kind, reason_code, starts_at, approved_by)"
            + " values (?, 'hidden', 'privacy', now(), ?)",
        placeId,
        approver);
    assertThat(jdbc.queryForObject("select count(*) from app.place_restrictions", Integer.class))
        .isEqualTo(1);

    assertViolates(
        "place_restrictions_hidden_reason_check",
        () ->
            jdbc.update(
                "insert into app.place_restrictions (place_id, kind, reason_code, starts_at,"
                    + " approved_by) values (?, 'hidden', 'business_load', now(), ?)",
                placeId,
                approver));
  }
}
