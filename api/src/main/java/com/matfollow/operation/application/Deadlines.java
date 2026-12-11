package com.matfollow.operation.application;

import com.matfollow.operation.persistence.SiteSettingMapper;
import com.matfollow.operation.persistence.SiteSettingRow;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 처리 기한 계산(설계 문서 F-24, POL-OPS-05). 영업일은 토·일·공휴일을 빼고 접수 다음 날부터 센다(민법 제157조). 공휴일은 운영 설정 {@code
 * holidays}에서 읽는다. 개인정보 요청 10일은 달력 날짜로 세고 마지막 날이 쉬는 날이면 다음 영업일로 미룬다(민법 제161조).
 */
@Component
public class Deadlines {

  static final String HOLIDAYS = "holidays";

  private final SiteSettingMapper settings;
  private final JsonMapper json;

  public Deadlines(SiteSettingMapper settings, JsonMapper json) {
    this.settings = settings;
    this.json = json;
  }

  /** {@code start} 다음 날부터 센 {@code days}번째 영업일. */
  public LocalDate businessDays(LocalDate start, int days) {
    Set<LocalDate> holidays = holidays();
    LocalDate day = start;
    int counted = 0;
    while (counted < days) {
      day = day.plusDays(1);
      if (isWorkday(day, holidays)) {
        counted++;
      }
    }
    return day;
  }

  /** 달력 {@code days}일 뒤. 그날이 쉬는 날이면 다음 영업일. */
  public LocalDate calendarDays(LocalDate start, int days) {
    Set<LocalDate> holidays = holidays();
    LocalDate day = start.plusDays(days);
    while (!isWorkday(day, holidays)) {
      day = day.plusDays(1);
    }
    return day;
  }

  static boolean isWorkday(LocalDate day, Set<LocalDate> holidays) {
    return day.getDayOfWeek() != DayOfWeek.SATURDAY
        && day.getDayOfWeek() != DayOfWeek.SUNDAY
        && !holidays.contains(day);
  }

  private Set<LocalDate> holidays() {
    Set<LocalDate> result = new HashSet<>();
    for (SiteSettingRow row : settings.findByKeys(List.of(HOLIDAYS))) {
      // 형식은 DB CHECK(site_setting_value_is_valid)가 보장한다: { "2027": [{ "date": "2027-01-01", ... }]
      // }
      JsonNode root = json.readTree(row.value());
      for (JsonNode year : root) {
        for (JsonNode day : year) {
          result.add(LocalDate.parse(day.get("date").asString()));
        }
      }
    }
    return result;
  }
}
