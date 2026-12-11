package com.matfollow.place.application;

import org.jspecify.annotations.Nullable;

/**
 * 국내 주소의 앞부분에서 시·도와 시·군·구를 읽는다(지역 페이지 {@code /area/{시도}/{시군구}}, FR-PAGE-03). 인허가 주소는 "서울특별시 중구 …",
 * "경기도 성남시 분당구 …" 처럼 행정구역 이름으로 시작한다. 자치구가 아닌 구(성남시 분당구)는 시와 구를 함께 시·군·구로 본다. 읽지 못하면 비운다.
 */
final class KoreanRegions {

  record Region(@Nullable String adminArea, @Nullable String locality) {}

  private KoreanRegions() {}

  static Region of(@Nullable String address) {
    if (address == null || address.isBlank()) {
      return new Region(null, null);
    }
    String[] parts = address.strip().split("\\s+");
    String area = parts[0];
    if (!(area.endsWith("시") || area.endsWith("도"))) {
      return new Region(null, null);
    }
    if (parts.length < 2 || !isLocality(parts[1])) {
      return new Region(area, null);
    }
    String locality = parts[1];
    if (locality.endsWith("시") && parts.length > 2 && parts[2].endsWith("구")) {
      locality = locality + " " + parts[2];
    }
    return new Region(area, locality.length() <= 50 ? locality : null);
  }

  private static boolean isLocality(String part) {
    return part.endsWith("시") || part.endsWith("군") || part.endsWith("구");
  }
}
