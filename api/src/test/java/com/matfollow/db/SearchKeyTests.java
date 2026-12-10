package com.matfollow.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** 이름 검색용 생성 열(search_key, initials_key)을 확인한다. */
class SearchKeyTests extends DbTestSupport {

  @Test
  void searchKeyDropsSpacesAndPunctuationAndLowercases() {
    assertThat(searchKey("을지로 집")).isEqualTo("을지로집");
    assertThat(searchKey("(주)맛집 & Bar!")).isEqualTo("주맛집bar");
    assertThat(searchKey("Café·Noir")).isEqualTo("cafénoir");
  }

  @Test
  void placeNameFillsSearchAndInitialsKeys() {
    long placeId =
        jdbc.queryForObject(
            "insert into app.places (public_id, slug, source, name, address)"
                + " values ('p000000001', 'a', 'manual', '을지로 집 2호점', '서울') returning id",
            Long.class);

    Map<String, Object> row =
        jdbc.queryForMap("select search_key, initials_key from app.places where id = ?", placeId);

    assertThat(row).containsEntry("search_key", "을지로집2호점").containsEntry("initials_key", "ㅇㅈㄹㅈ2ㅎㅈ");
  }

  @Test
  void renamingAPlaceRecomputesKeys() {
    long placeId = place("p000000001");

    jdbc.update("update app.places set name = '맛팔로우 식당' where id = ?", placeId);

    assertThat(
            jdbc.queryForObject(
                "select initials_key from app.places where id = ?", String.class, placeId))
        .isEqualTo("ㅁㅍㄹㅇㅅㄷ");
  }

  @Test
  void licensePlacesHaveSearchKeyButNoInitialsKey() {
    jdbc.update(
        "insert into app.license_places (mgmt_no, service_code, name, is_open, synced_at)"
            + " values ('L1', 'general_restaurant', '을지로 집', true, now())");

    assertThat(
            jdbc.queryForObject(
                "select search_key from app.license_places where mgmt_no = 'L1'", String.class))
        .isEqualTo("을지로집");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from information_schema.columns where table_schema = 'app'"
                    + " and table_name = 'license_places' and column_name = 'initials_key'",
                Integer.class))
        .isZero();
  }

  @Test
  void trigramIndexesFindPartialNames() {
    place("p000000001");

    assertThat(
            jdbc.queryForObject(
                "select count(*) from app.places where search_key like '%' || app.search_key('지로') || '%'",
                Integer.class))
        .isEqualTo(1);
    assertThat(
            jdbc.queryForList(
                "select indexname from pg_indexes where schemaname = 'app'"
                    + " and indexdef like '%gin_trgm_ops%' order by indexname",
                String.class))
        .containsExactly(
            "license_places_search_key_trgm_idx",
            "place_names_initials_key_trgm_idx",
            "place_names_search_key_trgm_idx",
            "places_initials_key_trgm_idx",
            "places_search_key_trgm_idx");
  }

  private String searchKey(String name) {
    return jdbc.queryForObject("select app.search_key(?)", String.class, name);
  }
}
