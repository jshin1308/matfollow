package com.matfollow.operation;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;

/** 견본 공개 API: GET /api/v1/site-settings(API 명세서 8.1). 코드의 공개 허용 키만 돌려준다. */
@ApiTest
@Transactional
class SiteSettingsApiTests {

  @Autowired MockMvcTester mvc;
  @Autowired JdbcTemplate jdbc;

  void setting(String key, String json) {
    jdbc.update(
        "insert into app.site_settings (key, value) values (?, ?::jsonb)"
            + " on conflict (key) do update set value = excluded.value",
        key,
        json);
  }

  MvcTestResult get() {
    return mvc.get().uri("/api/v1/site-settings").exchange();
  }

  @Test
  void maintenanceIsOffByDefault() {
    var result = get();

    assertThat(result)
        .hasStatusOk()
        .bodyJson()
        .isStrictlyEqualTo("{\"maintenance\": {\"enabled\": false, \"message\": null}}");
  }

  @Test
  void missingSettingIsNull() {
    jdbc.update("delete from app.site_settings where key = 'maintenance'");

    assertThat(get()).hasStatusOk().bodyJson().isStrictlyEqualTo("{\"maintenance\": null}");
  }

  @Test
  void returnsOnlyKnownFieldsOfAllowlistedKeys() {
    setting("maintenance", "{\"enabled\": true, \"message\": \"점검 중\", \"internalNote\": \"x\"}");
    setting("operator_alert_emails", "{\"recipients\": [\"ops@example.com\"]}");

    var result = get();

    assertThat(result)
        .hasStatusOk()
        .bodyJson()
        .isStrictlyEqualTo("{\"maintenance\": {\"enabled\": true, \"message\": \"점검 중\"}}");
  }

  @Test
  void isCacheableByTheCdnWithoutCookies() {
    var result = get();

    assertThat(result)
        .hasHeader("Cache-Control", "max-age=0, public, s-maxage=300")
        .doesNotContainHeader("Set-Cookie");
    assertThat(result.getResponse().getHeader("ETag")).matches("\"[0-9a-f]{64}\"");
  }

  @Test
  void answersNotModifiedForTheSameETag() {
    String etag = get().getResponse().getHeader("ETag");

    var result = mvc.get().uri("/api/v1/site-settings").header("If-None-Match", etag).exchange();

    assertThat(result).hasStatus(HttpStatus.NOT_MODIFIED);
  }

  @Test
  void eTagChangesWhenTheSettingChanges() {
    String before = get().getResponse().getHeader("ETag");
    setting("maintenance", "{\"enabled\": true, \"message\": null}");

    assertThat(get().getResponse().getHeader("ETag")).isNotEqualTo(before);
  }
}
