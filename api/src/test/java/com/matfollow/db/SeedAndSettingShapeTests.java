package com.matfollow.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 공통 코드 처음 값과 운영 설정 키의 값 형식(결정 기록 0016). 코드 값의 원본은 서비스 정책서 POL-INQ-02, POL-RESTRICT-03,
 * POL-CONT-02이다.
 */
class SeedAndSettingShapeTests extends DbTestSupport {

  List<String> activeCodes(String group) {
    return jdbc.queryForList(
        "select code from app.common_codes where group_code = ? and is_active order by sort_order",
        String.class,
        group);
  }

  String koLabel(String group, String code) {
    return jdbc.queryForObject(
        "select label from app.common_code_labels where group_code = ? and code = ? and lang = 'ko'",
        String.class,
        group,
        code);
  }

  // 공통 코드 처음 값

  @Test
  void inquiryTypesFollowThePolicyInOrder() {
    assertThat(activeCodes("inquiry_type"))
        .containsExactly(
            "info_error",
            "link_error",
            "video_submission",
            "exclusion_request",
            "rights_holder",
            "ad_inquiry",
            "privacy_request",
            "service_feedback");
  }

  @Test
  void restrictionReasonsFollowThePolicy() {
    assertThat(activeCodes("restriction_reason"))
        .containsExactly(
            "business_load",
            "review_attack",
            "closure",
            "privacy",
            "safety",
            "legal",
            "evidence_gone");
  }

  @Test
  void skipReasonsFollowThePolicy() {
    assertThat(activeCodes("skip_reason"))
        .containsExactly(
            "unidentifiable",
            "overseas",
            "conflict",
            "not_food",
            "duplicate",
            "wrong_link",
            "content_gone",
            "not_original");
  }

  @Test
  void everySeededCodeHasAKoreanLabel() {
    Integer missing =
        jdbc.queryForObject(
            "select count(*) from app.common_codes c where not exists (select 1 from"
                + " app.common_code_labels l where l.group_code = c.group_code and l.code = c.code"
                + " and l.lang = 'ko')",
            Integer.class);

    assertThat(missing).isZero();
    assertThat(koLabel("inquiry_type", "rights_holder")).isEqualTo("권리자 요청(출연자·소속사)");
    assertThat(koLabel("skip_reason", "content_gone")).isEqualTo("영상 삭제·비공개");
  }

  @Test
  void groupsWithoutAnOfficialListAreNotSeeded() {
    assertThat(activeCodes("business_type")).isEmpty();
    assertThat(activeCodes("menu_size")).isEmpty();
  }

  @Test
  void foodGroupsAreTheNineMapFilterChoicesInOrder() {
    // 결정 기록 0036: 한국표준산업분류 음식점업을 지도 필터 9개로 묶음.
    assertThat(activeCodes("food_group"))
        .containsExactly(
            "korean",
            "chinese",
            "japanese",
            "western",
            "other_foreign",
            "snack",
            "chicken_fastfood",
            "cafe_dessert",
            "pub");
    assertThat(koLabel("food_group", "other_foreign")).isEqualTo("아시아·기타 외국식");
    assertThat(koLabel("food_group", "cafe_dessert")).isEqualTo("카페·디저트");
  }

  // 운영 설정 기본값

  String setting(String key) {
    return jdbc.queryForObject(
        "select value::text from app.site_settings where key = ?", String.class, key);
  }

  @Test
  void settingsStartWithSafeDefaults() {
    assertThat(setting("maintenance")).isEqualTo("{\"enabled\": false, \"message\": null}");
    assertThat(setting("operator_alert_emails")).isEqualTo("{\"recipients\": []}");
    assertThat(setting("holidays")).isEqualTo("{}");
  }

  // 운영 설정 값 형식

  void put(String key, String json) {
    jdbc.update(
        "insert into app.site_settings (key, value) values (?, ?::jsonb)"
            + " on conflict (key) do update set value = excluded.value",
        key,
        json);
  }

  @Test
  void validValuesAreAccepted() {
    put("maintenance", "{\"enabled\": true, \"message\": \"DB 점검 중이에요\"}");
    put("operator_alert_emails", "{\"recipients\": [\"ops@example.com\", \"owner@example.org\"]}");
    put(
        "holidays",
        "{\"2027\": [{\"date\": \"2027-01-01\", \"name\": \"1월 1일\"},"
            + " {\"date\": \"2027-02-09\", \"name\": \"설날 대체공휴일\"}]}");

    assertThat(setting("holidays")).contains("2027-02-09");
  }

  @Test
  void otherKeysAreNotChecked() {
    put("inquiry_hourly_limit", "100");

    assertThat(setting("inquiry_hourly_limit")).isEqualTo("100");
  }

  @Test
  void maintenanceNeedsABooleanEnabled() {
    assertViolates("site_settings_value_check", () -> put("maintenance", "\"on\""));
  }

  @Test
  void maintenanceMessageIsAtMost200Characters() {
    String message = "가".repeat(201);
    assertViolates(
        "site_settings_value_check",
        () -> put("maintenance", "{\"enabled\": true, \"message\": \"" + message + "\"}"));
  }

  @Test
  void alertRecipientsMustLookLikeEmailAddresses() {
    assertViolates(
        "site_settings_value_check",
        () -> put("operator_alert_emails", "{\"recipients\": [\"not-an-address\"]}"));
  }

  @Test
  void alertRecipientsAreAtMostTen() {
    String eleven =
        String.join(
            ", ", java.util.Collections.nCopies(11, "\"ops@example.com\"").toArray(String[]::new));
    assertViolates(
        "site_settings_value_check",
        () -> put("operator_alert_emails", "{\"recipients\": [" + eleven + "]}"));
  }

  @Test
  void holidayDatesMustBelongToTheirYear() {
    assertViolates(
        "site_settings_value_check",
        () -> put("holidays", "{\"2027\": [{\"date\": \"2028-01-01\", \"name\": \"1월 1일\"}]}"));
  }

  @Test
  void holidaysNeedANameAndAnIsoDate() {
    assertViolates(
        "site_settings_value_check",
        () -> put("holidays", "{\"2027\": [{\"date\": \"2027-1-1\", \"name\": \"1월 1일\"}]}"));
  }

  @Test
  void holidayDatesMustExistOnTheCalendar() {
    assertViolates(
        "site_settings_value_check",
        () -> put("holidays", "{\"2027\": [{\"date\": \"2027-02-30\", \"name\": \"없는 날\"}]}"));
  }

  // 약관·처리방침 첫 판(출시 전 초안). 빈칸과 법률 검토가 남아 있다.

  @Test
  void termsAndPrivacyDraftsArePublishedAsFirstVersion() {
    for (String kind : List.of("terms", "privacy")) {
      var row =
          jdbc.queryForMap(
              "select body, published_at, effective_on from app.site_documents"
                  + " where kind = ? and lang = 'ko' and version = 1",
              kind);
      String body = (String) row.get("body");
      assertThat(row.get("published_at")).as(kind).isNotNull();
      // 시행일은 출시일을 정할 때 넣는다.
      assertThat(row.get("effective_on")).as(kind).isNull();
      assertThat(body).as(kind).startsWith("**출시 전 초안이에요.");
      // 화면의 마크다운은 표를 그리지 않으므로 목록으로 쓴다.
      assertThat(body).as(kind).doesNotContain("|");
    }
    String terms = documentBody("terms");
    assertThat(terms).contains("### 제1조 목적", "### 제13조 준거법과 관할", "[출시 전 기입: 운영자 명칭]");
    // YouTube API 서비스 개발자 정책 III.A: 약관에 YouTube 서비스 약관을 알린다.
    assertThat(terms).contains("(https://www.youtube.com/t/terms)");
    String privacy = documentBody("privacy");
    assertThat(privacy)
        .contains(
            "### 제1조 처리하는 개인정보와 목적, 보유 기간",
            "### 제11조 처리방침의 변경",
            "[출시 전 기입: 보호책임자 이름]",
            "[출시 전 기입: 보호책임자 연락처]",
            "(https://policies.google.com/privacy)");
  }

  String documentBody(String kind) {
    return jdbc.queryForObject(
        "select body from app.site_documents where kind = ? and lang = 'ko' and version = 1",
        String.class,
        kind);
  }
}
