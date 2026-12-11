package com.matfollow.place;

import static com.matfollow.support.AdminApi.etag;
import static com.matfollow.support.AdminApi.read;
import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import com.matfollow.support.AdminApi;
import com.matfollow.support.OperatorLogins;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** 관리자 가게 관리 API(FR-ADMIN-09·15·19, API 명세서 9.4). */
@ApiTest
class AdminPlacesApiTests {

  @Autowired MockMvcTester mvc;
  @Autowired OperatorLogins logins;
  @Autowired JdbcTemplate jdbc;

  AdminApi api;

  @BeforeEach
  void login() {
    api = AdminApi.owner(mvc, logins);
  }

  /** 시험용 인허가 식당 한 곳. */
  String licensePlace(String name, boolean open, double lng, double lat) {
    String mgmtNo = "T-" + UUID.randomUUID().toString().substring(0, 12);
    jdbc.update(
        """
        insert into app.license_places
          (mgmt_no, service_code, name, road_address, is_open, status_name, closed_on, geom, synced_at)
        values (?, 'general_restaurant', ?, '서울특별시 중구 을지로 1', ?, ?, ?,
                st_setsrid(st_makepoint(?, ?), 4326)::geography, now())
        """,
        mgmtNo,
        name,
        open,
        open ? "영업" : "폐업",
        open ? null : java.sql.Date.valueOf("2026-11-30"),
        lng,
        lat);
    return mgmtNo;
  }

  MvcTestResult createManual(String name, boolean confirmed) {
    return api.post(
        "/api/v1/admin/places",
        Map.of(
            "manual",
            Map.of(
                "name",
                name,
                "address",
                "경기도 성남시 분당구 판교역로 1",
                "location",
                Map.of("longitude", 127.11, "latitude", 37.39),
                "confirmedNotInLicense",
                confirmed)));
  }

  @Test
  void registersALicensePlaceOnceWithItsRegionAndOpenStatus() {
    String mgmtNo = licensePlace("을지로 골뱅이 " + UUID.randomUUID(), true, 126.99, 37.566);

    MvcTestResult created = api.post("/api/v1/admin/places", Map.of("licenseMgmtNo", mgmtNo));

    assertThat(created).hasStatus(HttpStatus.CREATED);
    assertThat(created.getResponse().getHeader("Location")).startsWith("/api/v1/admin/places/");
    assertThat(created).bodyJson().extractingPath("$.source").isEqualTo("license");
    assertThat(created).bodyJson().extractingPath("$.adminArea").isEqualTo("서울특별시");
    assertThat(created).bodyJson().extractingPath("$.locality").isEqualTo("중구");
    assertThat(created).bodyJson().extractingPath("$.status").isEqualTo("open");
    assertThat(created).bodyJson().extractingPath("$.location.longitude").isEqualTo(126.99);
    String publicId = read(created, "$.publicId");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from app.admin_audit_logs where target_table = 'places' and target_id = ?",
                Integer.class,
                publicId))
        .isEqualTo(1);

    assertThat(api.post("/api/v1/admin/places", Map.of("licenseMgmtNo", mgmtNo)))
        .hasStatus(HttpStatus.CONFLICT);
  }

  @Test
  void aClosedLicensePlaceStartsClosedOnItsClosingDay() {
    String mgmtNo = licensePlace("폐업한 집 " + UUID.randomUUID(), false, 126.98, 37.56);

    MvcTestResult created = api.post("/api/v1/admin/places", Map.of("licenseMgmtNo", mgmtNo));

    assertThat(created).bodyJson().extractingPath("$.status").isEqualTo("closed");
    assertThat(created).bodyJson().extractingPath("$.closedOn").isEqualTo("2026-11-30");
  }

  @Test
  void manualRegistrationStopsWhenTheSameNameIsInTheLicenseDataNearby() {
    String name = "판교 국밥 " + UUID.randomUUID().toString().substring(0, 6);
    licensePlace(name, true, 127.1101, 37.3901);

    assertThat(createManual(name, false)).hasStatus(HttpStatus.CONFLICT);

    MvcTestResult confirmed = createManual(name, true);
    assertThat(confirmed).hasStatus(HttpStatus.CREATED);
    assertThat(confirmed).bodyJson().extractingPath("$.source").isEqualTo("manual");
    assertThat(confirmed).bodyJson().extractingPath("$.locality").isEqualTo("성남시 분당구");
    assertThat(confirmed).bodyJson().extractingPath("$.coordSource").isEqualTo("manual");
  }

  @Test
  void requestNeedsExactlyOneWayToRegister() {
    assertThat(api.post("/api/v1/admin/places", Map.of())).hasStatus(HttpStatus.BAD_REQUEST);
  }

  @Test
  void patchUsesIfMatchAndRebuildsTheSlug() {
    MvcTestResult created = createManual("처음 이름 " + UUID.randomUUID(), true);
    String uri = "/api/v1/admin/places/" + read(created, "$.publicId");

    assertThat(api.patch(uri, Map.of("name", "새 이름"), null))
        .hasStatus(HttpStatus.PRECONDITION_REQUIRED);
    assertThat(api.patch(uri, Map.of("name", "새 이름"), "\"stale\""))
        .hasStatus(HttpStatus.PRECONDITION_FAILED);

    MvcTestResult patched =
        api.patch(
            uri,
            Map.of("name", "을지로 새 이름!", "verified", true, "ownerChangedOn", "2026-01-02"),
            etag(created));

    assertThat(patched).hasStatusOk();
    assertThat(patched).bodyJson().extractingPath("$.slug").isEqualTo("을지로-새-이름");
    assertThat(patched).bodyJson().extractingPath("$.ownerChangedOn").isEqualTo("2026-01-02");
    assertThat(etag(patched)).isNotEqualTo(etag(created));
    assertThat(api.patch(uri, Map.of("unknown", 1), etag(patched)))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(api.patch(uri, "{\"name\":null}", etag(patched))).hasStatus(HttpStatus.BAD_REQUEST);
  }

  @Test
  void hoursLinksAndNamesAreReplacedAndChangeTheEtag() {
    MvcTestResult created = createManual("시간 바꾸는 집 " + UUID.randomUUID(), true);
    String uri = "/api/v1/admin/places/" + read(created, "$.publicId");

    MvcTestResult hours =
        api.put(
            uri + "/hours",
            Map.of(
                "hours",
                List.of(
                    Map.of(
                        "weekday",
                        5,
                        "opensAt",
                        "18:00",
                        "closesAt",
                        "02:00",
                        "closesNextDay",
                        true,
                        "dayOff",
                        false,
                        "memo",
                        "브레이크 없음"),
                    Map.of("weekday", 7, "closesNextDay", false, "dayOff", true))),
            etag(created));
    assertThat(hours).hasStatusOk();
    assertThat(hours).bodyJson().extractingPath("$.hours.length()").isEqualTo(2);
    assertThat(hours).bodyJson().extractingPath("$.hours[0].opensAt").isEqualTo("18:00:00");

    MvcTestResult links =
        api.put(
            uri + "/links",
            Map.of(
                "links",
                List.of(
                    Map.of("service", "kakao_map", "url", "https://place.map.kakao.com/12345"),
                    Map.of(
                        "service", "catchtable", "url", "https://app.catchtable.co.kr/ct/shop/x"))),
            etag(hours));
    assertThat(links).hasStatusOk();
    assertThat(links).bodyJson().extractingPath("$.links[0].kind").isEqualTo("booking");

    MvcTestResult names =
        api.put(
            uri + "/names",
            Map.of("names", List.of(Map.of("name", "간판 이름", "kind", "alias"))),
            etag(links));
    assertThat(names).hasStatusOk();
    assertThat(names).bodyJson().extractingPath("$.names[0].name").isEqualTo("간판 이름");
    assertThat(etag(names)).isNotEqualTo(etag(links));
  }

  @Test
  void linksOutsideTheServiceDomainOrNotHttpsAreRejected() {
    MvcTestResult created = createManual("링크 집 " + UUID.randomUUID(), true);
    String uri = "/api/v1/admin/places/" + read(created, "$.publicId") + "/links";

    assertThat(
            api.put(
                uri,
                Map.of(
                    "links",
                    List.of(
                        Map.of(
                            "service", "kakao_map", "url", "https://evil.example/map.kakao.com"))),
                etag(created)))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(
            api.put(
                uri,
                Map.of(
                    "links", List.of(Map.of("service", "website", "url", "http://shop.example"))),
                etag(created)))
        .hasStatus(HttpStatus.BAD_REQUEST);
  }

  @Test
  void closingDayFromAnOperatorBecomesThePlaceStatus() {
    MvcTestResult created = createManual("문 닫은 집 " + UUID.randomUUID(), true);
    String uri = "/api/v1/admin/places/" + read(created, "$.publicId");

    MvcTestResult recorded =
        api.post(
            uri + "/status-events",
            Map.of("status", "closed", "observedOn", "2026-12-01", "evidence", "공식 인스타그램 공지"));

    assertThat(recorded).hasStatus(HttpStatus.CREATED);
    assertThat(recorded).bodyJson().extractingPath("$.status").isEqualTo("closed");
    assertThat(recorded).bodyJson().extractingPath("$.closedOn").isEqualTo("2026-12-01");
    assertThat(recorded).bodyJson().extractingPath("$.statusEvents.length()").isEqualTo(1);
  }

  @Test
  void searchFindsByNameAliasAndInitialsAndPages() {
    String tag = UUID.randomUUID().toString().substring(0, 6);
    for (int i = 0; i < 3; i++) {
      createManual("초성시험 칼국수 " + tag + i, true);
    }

    MvcTestResult first = api.get("/api/v1/admin/places?q=초성시험칼국수" + tag + "&pageSize=2");
    assertThat(first).hasStatusOk();
    assertThat(first).bodyJson().extractingPath("$.items.length()").isEqualTo(2);
    assertThat(first).bodyJson().extractingPath("$.totalSize").isEqualTo(3);
    String token = read(first, "$.nextPageToken");
    assertThat(token).isNotEmpty();

    MvcTestResult second =
        api.get("/api/v1/admin/places?q=초성시험칼국수" + tag + "&pageSize=2&pageToken=" + token);
    assertThat(second).bodyJson().extractingPath("$.items.length()").isEqualTo(1);
    assertThat(second).bodyJson().extractingPath("$.nextPageToken").isEqualTo("");

    assertThat(api.get("/api/v1/admin/places?q=다른검색&pageToken=" + token))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(api.get("/api/v1/admin/places?q=ㅊㅅㅅㅎ").getResponse().getStatus()).isEqualTo(200);
    assertThat(read(api.get("/api/v1/admin/places?q=ㅊㅅㅅㅎㅋㄱㅅ"), "$.totalSize").toString())
        .isNotEqualTo("0");
  }

  @Test
  void deletedPlacesMoveToTheTrash() {
    MvcTestResult created = createManual("지울 집 " + UUID.randomUUID(), true);
    String publicId = read(created, "$.publicId");

    assertThat(api.delete("/api/v1/admin/places/" + publicId, etag(created)))
        .hasStatus(HttpStatus.NO_CONTENT);
    assertThat(api.get("/api/v1/admin/places/" + publicId))
        .bodyJson()
        .extractingPath("$.deletedAt")
        .isNotNull();
    assertThat(api.patch("/api/v1/admin/places/" + publicId, Map.of("name", "x"), "*"))
        .hasStatus(HttpStatus.NOT_FOUND);
  }

  @Test
  void licenseSearchMarksPlacesAlreadyRegistered() {
    String name = "검색될 분식 " + UUID.randomUUID().toString().substring(0, 6);
    String mgmtNo = licensePlace(name, true, 126.9, 37.5);
    api.post("/api/v1/admin/places", Map.of("licenseMgmtNo", mgmtNo));

    MvcTestResult found = api.get("/api/v1/admin/license-places?q=" + name.replace(" ", ""));

    assertThat(found).hasStatusOk();
    assertThat(found).bodyJson().extractingPath("$.items[0].mgmtNo").isEqualTo(mgmtNo);
    assertThat(found).bodyJson().extractingPath("$.items[0].linkedPlace").isNotNull();
  }
}
