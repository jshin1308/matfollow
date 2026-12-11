package com.matfollow.place;

import static com.matfollow.support.AdminApi.read;
import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import com.matfollow.support.AdminApi;
import com.matfollow.support.OperatorLogins;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** 노출 조치(FR-ADMIN-12, POL-PRIV·POL-OPS 숨김 기간 규칙). */
@ApiTest
class AdminRestrictionsApiTests {

  @Autowired MockMvcTester mvc;
  @Autowired OperatorLogins logins;

  AdminApi api;
  String place;

  @BeforeEach
  void setUp() {
    api = AdminApi.owner(mvc, logins);
    MvcTestResult created =
        api.post(
            "/api/v1/admin/places",
            Map.of(
                "manual",
                Map.of(
                    "name",
                    "조치 시험 식당 " + UUID.randomUUID(),
                    "address",
                    "경기도 성남시 분당구 판교역로 2",
                    "location",
                    Map.of("longitude", 127.111, "latitude", 37.394),
                    "confirmedNotInLicense",
                    true)));
    assertThat(created).hasStatus(HttpStatus.CREATED);
    place = read(created, "$.publicId");
  }

  MvcTestResult apply(String kind, String reason, @Nullable Instant endsAt) {
    Map<String, Object> body = new HashMap<>();
    body.put("kind", kind);
    body.put("reasonCode", reason);
    if (endsAt != null) {
      body.put("endsAt", endsAt.toString());
    }
    return api.post("/api/v1/admin/places/" + place + "/restrictions", body);
  }

  static Instant inDays(int days) {
    return Instant.now().plus(days, ChronoUnit.DAYS);
  }

  @Test
  void hidingNeedsAnEndWithinNinetyDaysUnlessTheReasonAllowsNone() {
    assertThat(apply("hidden", "business_load", null))
        .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT)
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("RESTRICTION_PERIOD_INVALID");
    assertThat(apply("hidden", "business_load", inDays(91)))
        .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT)
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("RESTRICTION_PERIOD_INVALID");

    assertThat(apply("hidden", "business_load", inDays(30))).hasStatus(HttpStatus.CREATED);
    MvcTestResult indefinite = apply("hidden", "privacy", null);
    assertThat(indefinite).hasStatus(HttpStatus.CREATED);
    assertThat(indefinite).bodyJson().extractingPath("$.active").isEqualTo(true);
    assertThat(indefinite).bodyJson().extractingPath("$.endsAt").isNull();
  }

  @Test
  void rejectsUnknownKindsReasonsAndPastPeriods() {
    assertThat(apply("banned", "privacy", null)).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(apply("ranking_excluded", "no_such_reason", null)).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(apply("ranking_excluded", "review_attack", inDays(-1)))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(
            api.post(
                "/api/v1/admin/places/" + UUID.randomUUID() + "/restrictions",
                Map.of("kind", "hidden", "reasonCode", "privacy")))
        .hasStatus(HttpStatus.NOT_FOUND);
  }

  @Test
  void endingARestrictionTwiceIsAConflict() {
    MvcTestResult created = apply("ranking_excluded", "review_attack", null);
    assertThat(created).hasStatus(HttpStatus.CREATED);
    Integer id = read(created, "$.id");

    MvcTestResult ended = api.post("/api/v1/admin/place-restrictions/" + id + ":end", null);
    assertThat(ended).hasStatusOk();
    assertThat(ended).bodyJson().extractingPath("$.active").isEqualTo(false);
    assertThat(api.post("/api/v1/admin/place-restrictions/" + id + ":end", null))
        .hasStatus(HttpStatus.CONFLICT);

    MvcTestResult list = api.get("/api/v1/admin/places/" + place + "/restrictions");
    assertThat(list).hasStatusOk();
    List<Integer> ids = read(list, "$.items[*].id");
    assertThat(ids).contains(id);
    List<String> reasons = read(list, "$.reasons[*].label");
    assertThat(reasons).contains("사생활 침해", "리뷰 공격");
  }
}
