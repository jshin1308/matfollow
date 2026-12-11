package com.matfollow.content;

import static com.matfollow.support.AdminApi.etag;
import static com.matfollow.support.AdminApi.read;
import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import com.matfollow.support.AdminApi;
import com.matfollow.support.OperatorLogins;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** 공개 화면 API(API 명세서 8.2·8.3, 설계 문서 F-07·F-08). 운영 API로 근거를 공개한 뒤 로그인 없이 읽는다. */
@ApiTest
class PublicCatalogApiTests {

  @Autowired MockMvcTester mvc;
  @Autowired OperatorLogins logins;
  @Autowired JdbcTemplate jdbc;

  AdminApi admin;
  String suffix;
  long channelId;
  String host;

  /** 시험마다 다른 작은 영역(다른 시험의 가게와 섞이지 않게). */
  double baseLng;

  double baseLat;

  @BeforeEach
  void setUp() {
    admin = AdminApi.owner(mvc, logins);
    suffix = UUID.randomUUID().toString().substring(0, 6);
    baseLng = 126.0 + ThreadLocalRandom.current().nextInt(0, 400) * 0.005;
    baseLat = 35.0 + ThreadLocalRandom.current().nextInt(0, 400) * 0.005;
    host = read(admin.post("/api/v1/admin/people", Map.of("name", "먹방러" + suffix)), "$.publicId");
    channelId =
        ((Number)
                read(
                    admin.post(
                        "/api/v1/admin/channels",
                        Map.of(
                            "name",
                            "맛채널" + suffix,
                            "handle",
                            "mat" + suffix,
                            "ownerPersonId",
                            host)),
                    "$.id"))
            .longValue();
  }

  MvcTestResult get(String uri) {
    return mvc.get().uri(uri).exchange();
  }

  String pinsUri() {
    return "/api/v1/map/pins?zoom=14&bbox="
        + (baseLng - 0.001)
        + ","
        + (baseLat - 0.001)
        + ","
        + (baseLng + 0.003)
        + ","
        + (baseLat + 0.003);
  }

  String place(String name, double dLng, String sigungu) {
    MvcTestResult created =
        admin.post(
            "/api/v1/admin/places",
            Map.of(
                "manual",
                Map.of(
                    "name",
                    name,
                    "address",
                    "서울특별시 마포구 양화로 " + ThreadLocalRandom.current().nextInt(1, 999),
                    "location",
                    Map.of("longitude", baseLng + dLng, "latitude", baseLat),
                    "sigunguCode",
                    sigungu,
                    "confirmedNotInLicense",
                    true)));
    assertThat(created).hasStatus(HttpStatus.CREATED);
    return read(created, "$.publicId");
  }

  /** 새 영상을 등록하고 가게를 이어 근거를 만든다. {@code full}이면 요약·장면 시각·메뉴까지 채워 공개한다. */
  record Evidence(String mediaId, long visitId, String visitEtag) {}

  Evidence evidence(String placeId, boolean publish, boolean full) {
    Map<String, Object> body = new HashMap<>();
    body.put("url", "https://youtu.be/" + AdminContentApiTests.videoId());
    body.put("channelId", channelId);
    body.put("title", "노포 탐방 " + suffix);
    body.put("publishedOn", "2026-10-01");
    body.put("sponsored", false);
    MvcTestResult media = admin.post("/api/v1/admin/media-items", body);
    String mediaId = read(media, "$.publicId");
    MvcTestResult visit =
        admin.post(
            "/api/v1/admin/media-items/" + mediaId + "/visits",
            Map.of("placeId", placeId),
            etag(media));
    long visitId = ((Number) read(visit, "$.id")).longValue();
    String visitEtag = etag(visit);
    if (full) {
      MvcTestResult edited =
          admin.patch(
              "/api/v1/admin/visits/" + visitId,
              Map.of("sceneSec", 61, "summary", "골목 끝 파란 간판"),
              visitEtag);
      MvcTestResult menus =
          admin.put(
              "/api/v1/admin/visits/" + visitId + "/menus",
              Map.of("menus", List.of(Map.of("name", "칼국수"))),
              etag(edited));
      visitEtag = etag(menus);
    }
    if (publish) {
      MvcTestResult published =
          admin.post(
              "/api/v1/admin/visits/" + visitId + ":publish",
              AdminContentApiTests.fullChecklist(),
              visitEtag);
      assertThat(published).hasStatusOk();
      visitEtag = etag(published);
    }
    return new Evidence(mediaId, visitId, visitEtag);
  }

  void restrict(String placeId, String kind) {
    jdbc.update(
        """
        insert into app.place_restrictions (place_id, kind, reason_code, starts_at, ends_at, approved_by)
        select id, ?, 'business_load', now() - interval '1 hour', now() + interval '1 day', ?
          from app.places where public_id = ?
        """,
        kind,
        logins.createOperator("owner").userId(),
        placeId);
  }

  @Test
  void showsOnlyPlacesWithPublishedEvidenceAndHidesRestrictedOnes() {
    String draft = place("초안식당" + suffix, 0, "11440");
    evidence(draft, false, false);
    String one = place("한번식당" + suffix, 0.0005, "11440");
    evidence(one, true, false);
    String two = place("두번식당" + suffix, 0.001, "11440");
    evidence(two, true, true);
    evidence(two, true, false);
    String excluded = place("순위제외" + suffix, 0.0015, "11440");
    evidence(excluded, true, false);
    evidence(excluded, true, false);
    evidence(excluded, true, false);
    restrict(excluded, "ranking_excluded");
    String hidden = place("숨김식당" + suffix, 0.002, "11440");
    evidence(hidden, true, false);
    restrict(hidden, "hidden");

    MvcTestResult pins = get(pinsUri());
    assertThat(pins).hasStatusOk();
    assertThat(pins.getResponse().getContentType()).startsWith("application/geo+json");
    assertThat(pins.getResponse().getHeader("Cache-Control")).contains("public", "s-maxage=300");
    assertThat(pins.getResponse().getHeader("Set-Cookie")).isNull();
    assertThat(pins).bodyJson().extractingPath("$.type").isEqualTo("FeatureCollection");
    // 근거 수 순, 순위 제외는 근거가 많아도 뒤로. 초안만 있는 가게와 숨김 가게는 없다
    assertThat(pins)
        .bodyJson()
        .extractingPath("$.features[*].id")
        .isEqualTo(List.of(two, one, excluded));
    assertThat(pins).bodyJson().extractingPath("$.features[0].properties.visitCount").isEqualTo(2);
    assertThat(pins)
        .bodyJson()
        .extractingPath("$.features[0].geometry.coordinates[0]")
        .isEqualTo(baseLng + 0.001);

    assertThat(get("/api/v1/places/" + draft)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(get("/api/v1/places/" + hidden)).hasStatus(HttpStatus.NOT_FOUND);

    // 검색 노출 기준: 요약·장면 시각·메뉴를 갖춘 근거가 있는 가게만
    MvcTestResult detail = get("/api/v1/places/" + two);
    assertThat(detail).hasStatusOk();
    assertThat(detail).bodyJson().extractingPath("$.indexable").isEqualTo(true);
    assertThat(detail).bodyJson().extractingPath("$.visits.length()").isEqualTo(2);
    assertThat(detail).bodyJson().extractingPath("$.timezone").isEqualTo("Asia/Seoul");
    assertThat(AdminApi.body(detail)).contains("칼국수", "맛채널" + suffix, "먹방러" + suffix);
    assertThat(get("/api/v1/places/" + one))
        .bodyJson()
        .extractingPath("$.indexable")
        .isEqualTo(false);

    // 조건부 요청: 같은 ETag면 304
    String etag = detail.getResponse().getHeader("ETag");
    assertThat(mvc.get().uri("/api/v1/places/" + two).header("If-None-Match", etag).exchange())
        .hasStatus(HttpStatus.NOT_MODIFIED);
  }

  @Test
  void filtersPinsByPersonAndOpeningHoursAndMarksClosedPlaces() {
    String open = place("영업중" + suffix, 0, "11440");
    evidence(open, true, false);
    String otherChannel = place("다른채널" + suffix, 0.0005, "11440");
    long other =
        ((Number)
                read(admin.post("/api/v1/admin/channels", Map.of("name", "남의채널" + suffix)), "$.id"))
            .longValue();
    long saved = channelId;
    channelId = other;
    evidence(otherChannel, true, false);
    channelId = saved;

    // 지금(서울 시각) 영업 중인 시간대와 닫힌 시간대
    ZonedDateTime now = ZonedDateTime.now(ZoneId.of("Asia/Seoul"));
    int today = now.getDayOfWeek().getValue();
    MvcTestResult current = admin.get("/api/v1/admin/places/" + open);
    admin.put(
        "/api/v1/admin/places/" + open + "/hours",
        Map.of(
            "hours",
            List.of(
                Map.of(
                    "weekday",
                    today,
                    "opensAt",
                    "00:00",
                    "closesAt",
                    "00:00",
                    "closesNextDay",
                    true,
                    "dayOff",
                    false))),
        etag(current));

    assertThat(get(pinsUri() + "&personId=" + host))
        .bodyJson()
        .extractingPath("$.features[*].id")
        .isEqualTo(List.of(open));
    assertThat(get(pinsUri() + "&openNow=true"))
        .bodyJson()
        .extractingPath("$.features[*].id")
        .isEqualTo(List.of(open));

    // 폐업 가게는 남기되 뒤로 가고, 상세에 근처 가게를 준다
    String closed = place("폐업식당" + suffix, 0.001, "11440");
    evidence(closed, true, false);
    evidence(closed, true, false);
    assertThat(
            admin.post(
                "/api/v1/admin/places/" + closed + "/status-events",
                Map.of("status", "closed", "observedOn", "2026-12-01")))
        .hasStatus(HttpStatus.CREATED);
    assertThat(get(pinsUri())).bodyJson().extractingPath("$.features[2].id").isEqualTo(closed);
    MvcTestResult detail = get("/api/v1/places/" + closed);
    assertThat(detail).bodyJson().extractingPath("$.status").isEqualTo("closed");
    assertThat(detail).bodyJson().extractingPath("$.nearbyPlaces.length()").isEqualTo(2);
  }

  @Test
  void servesMediaPersonAreaSearchAndSitemap() {
    String placeId = place("을지로골뱅이" + suffix, 0, "11140");
    Evidence evidence = evidence(placeId, true, true);

    MvcTestResult media = get("/api/v1/media/" + evidence.mediaId());
    assertThat(media).hasStatusOk();
    assertThat(media).bodyJson().extractingPath("$.places[0].place.publicId").isEqualTo(placeId);
    assertThat(media).bodyJson().extractingPath("$.places[0].visit.sceneSec").isEqualTo(61);
    // 채널 이름과 프로그램 이름이 섞이지 않는다(프로그램이 없으면 null).
    assertThat(media).bodyJson().extractingPath("$.channel.name").isEqualTo("맛채널" + suffix);
    assertThat(media).bodyJson().extractingPath("$.programName").isNull();
    String url = read(media, "$.media.url");
    String id = url.substring(url.indexOf("v=") + 2);
    assertThat(get("/api/v1/media:lookup?url=https://youtu.be/" + id))
        .bodyJson()
        .extractingPath("$.media.publicId")
        .isEqualTo(evidence.mediaId());
    assertThat(get("/api/v1/media:lookup?url=https://vimeo.com/1"))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("UNSUPPORTED_URL");
    assertThat(get("/api/v1/media:lookup?url=https://youtu.be/" + AdminContentApiTests.videoId()))
        .hasStatus(HttpStatus.NOT_FOUND);

    MvcTestResult person = get("/api/v1/people/" + host);
    assertThat(person).hasStatusOk();
    assertThat(person).bodyJson().extractingPath("$.channels[0].name").isEqualTo("맛채널" + suffix);
    assertThat(person).bodyJson().extractingPath("$.places[0].publicId").isEqualTo(placeId);
    assertThat(person).bodyJson().extractingPath("$.indexable").isEqualTo(true);

    MvcTestResult area = get("/api/v1/areas/11140");
    assertThat(area).hasStatusOk();
    assertThat(AdminApi.body(area)).contains(placeId, "서울특별시 마포구");
    assertThat(get("/api/v1/areas/99999")).hasStatus(HttpStatus.NOT_FOUND);

    // 띄어쓰기·초성과 상관없이
    assertThat(AdminApi.body(get("/api/v1/search?q=" + "을지로 골뱅이" + suffix))).contains(placeId);
    assertThat(AdminApi.body(get("/api/v1/search?q=ㅇㅈㄹㄱㅂㅇ&type=place"))).contains(placeId);
    MvcTestResult people = get("/api/v1/search?q=먹방러" + suffix + "&type=person,channel");
    assertThat(people).bodyJson().extractingPath("$.people[0].publicId").isEqualTo(host);
    assertThat(people).bodyJson().extractingPath("$.places.length()").isEqualTo(0);
    assertThat(get("/api/v1/search?q=x&type=menu")).hasStatus(HttpStatus.BAD_REQUEST);

    String sitemap = AdminApi.body(get("/api/v1/seo/sitemap-entries"));
    assertThat(sitemap).contains(placeId, host, evidence.mediaId());

    // 권리자 요청으로 숨긴 출연자는 페이지가 없고 검색에 나오지 않는다(POL-NAME-07)
    jdbc.update("update app.people set visibility = 'hidden' where public_id = ?", host);
    assertThat(get("/api/v1/people/" + host)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(AdminApi.body(get("/api/v1/search?q=먹방러" + suffix + "&type=person")))
        .doesNotContain(host);
  }

  @Test
  void rejectsBadMapAreas() {
    assertThat(get("/api/v1/map/pins?zoom=14&bbox=1,2,3")).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(get("/api/v1/map/pins?zoom=14&bbox=127,37,126,38"))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(get("/api/v1/map/pins?zoom=14&bbox=120,30,130,40"))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(get("/api/v1/map/pins?zoom=23&bbox=126,37,127,38"))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(get("/api/v1/map/pins?zoom=7&bbox=124,33,132,39")).hasStatusOk();
  }

  @Test
  void servesPublishedDocumentsAndPublicCodesOnly() {
    String kind = "notice";
    int version =
        jdbc.queryForObject(
            "select coalesce(max(version), 0) + 1 from app.site_documents where kind = 'notice'",
            Integer.class);
    jdbc.update(
        "insert into app.site_documents (kind, version, body, published_at) values (?, ?, ?, now())",
        kind,
        version,
        "공지 " + suffix);
    jdbc.update(
        "insert into app.site_documents (kind, version, body) values (?, ?, '아직 게시 안 함')",
        kind,
        version + 1);

    MvcTestResult notice = get("/api/v1/site-documents/notice");
    assertThat(notice).bodyJson().extractingPath("$.version").isEqualTo(version);
    assertThat(AdminApi.body(notice)).contains("공지 " + suffix);
    assertThat(get("/api/v1/site-documents/review_policy")).hasStatus(HttpStatus.NOT_FOUND);

    MvcTestResult codes = get("/api/v1/common-codes/inquiry_type");
    assertThat(codes).hasStatusOk();
    assertThat(AdminApi.body(codes)).contains("rights_holder");
    assertThat(get("/api/v1/common-codes/skip_reason")).hasStatus(HttpStatus.NOT_FOUND);
  }
}
