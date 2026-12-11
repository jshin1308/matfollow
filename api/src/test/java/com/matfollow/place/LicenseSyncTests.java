package com.matfollow.place;

import static com.matfollow.support.AdminApi.read;
import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import com.matfollow.place.application.LicenseProperties;
import com.matfollow.place.application.LicenseRecord;
import com.matfollow.place.application.LicenseSource;
import com.matfollow.place.application.LicenseSyncService;
import com.matfollow.place.persistence.LicenseSyncMapper;
import com.matfollow.support.AdminApi;
import com.matfollow.support.OperatorLogins;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.support.TransactionTemplate;

/** 인허가 동기화(FR-DATA-01~04)를 가짜 원본과 실제 DB로 확인한다. */
@ApiTest
class LicenseSyncTests {

  /** 서울 광화문 부근의 EPSG:5174 좌표. */
  static final double X = 197_960;

  static final double Y = 452_300;

  @Autowired LicenseSyncMapper mapper;
  @Autowired LicenseProperties properties;
  @Autowired TransactionTemplate transactions;
  @Autowired ApplicationEventPublisher events;
  @Autowired JdbcTemplate jdbc;
  @Autowired MockMvcTester mvc;
  @Autowired OperatorLogins logins;

  AdminApi api;

  @BeforeEach
  void login() {
    api = AdminApi.owner(mvc, logins);
  }

  /** 일반음식점 목록만 돌려주는 가짜 원본. 쪽마다 두 행씩 나눠 준다. */
  static final class FakeSource implements LicenseSource {
    final List<LicenseRecord> rows = new ArrayList<>();
    final List<Instant> asked = new ArrayList<>();
    RuntimeException failure;

    @Override
    public Page fetch(String serviceCode, Instant changedSince, int pageNo) {
      if (failure != null) {
        throw failure;
      }
      if (!serviceCode.equals("general_restaurant")) {
        return new Page(List.of(), 0, 0);
      }
      asked.add(changedSince);
      int from = Math.min((pageNo - 1) * 2, rows.size());
      int to = Math.min(from + 2, rows.size());
      return new Page(rows.subList(from, to), 0, rows.size());
    }
  }

  LicenseSyncService.Result sync(FakeSource source) {
    LicenseSyncService service =
        new LicenseSyncService(source, mapper, properties, transactions, events, Clock.systemUTC());
    Long runId = service.start();
    assertThat(runId).isNotNull();
    return service.run(runId);
  }

  static LicenseRecord row(String mgmtNo, String name, boolean open, Instant updatedAt) {
    return new LicenseRecord(
        mgmtNo,
        "general_restaurant",
        name,
        "서울특별시 종로구 세종대로 172",
        null,
        "한식",
        open,
        open ? "영업" : "폐업",
        LocalDate.of(2010, 3, 2),
        open ? null : LocalDate.of(2026, 12, 1),
        X,
        Y,
        updatedAt);
  }

  static String mgmtNo() {
    return "S-" + UUID.randomUUID().toString().substring(0, 12);
  }

  @Test
  void loadsEveryPageAndPlacesThePointInSeoul() {
    FakeSource source = new FakeSource();
    Instant updated = Instant.parse("2026-12-01T00:00:00Z");
    List<String> ids = List.of(mgmtNo(), mgmtNo(), mgmtNo());
    ids.forEach(id -> source.rows.add(row(id, "동기화 식당 " + id, true, updated)));

    LicenseSyncService.Result result = sync(source);

    assertThat(result.status()).isEqualTo("ok");
    assertThat(result.inserted()).isEqualTo(3);
    Map<String, Object> point =
        jdbc.queryForMap(
            "select st_x(geom::geometry) as lng, st_y(geom::geometry) as lat"
                + " from app.license_places where mgmt_no = ?",
            ids.getFirst());
    assertThat((Double) point.get("lng")).isBetween(126.95, 127.0);
    assertThat((Double) point.get("lat")).isBetween(37.55, 37.6);
    Map<String, Object> run =
        jdbc.queryForMap(
            "select status, inserted_count, finished_at from app.sync_runs where id = ?",
            result.runId());
    assertThat(run.get("status")).isEqualTo("ok");
    assertThat(run.get("inserted_count")).isEqualTo(3);
    assertThat(run.get("finished_at")).isNotNull();

    LicenseSyncService.Result again = sync(source);

    assertThat(again.inserted()).isZero();
    assertThat(again.updated()).isZero();
    assertThat(source.asked.getLast()).isNotNull();
  }

  @Test
  void aClosedLicenseClosesTheLinkedPlaceWithTheRunAsEvidence() {
    FakeSource source = new FakeSource();
    String id = mgmtNo();
    source.rows.add(row(id, "폐업 예정 식당 " + id, true, Instant.parse("2026-11-01T00:00:00Z")));
    sync(source);
    MvcTestResult created = api.post("/api/v1/admin/places", Map.of("licenseMgmtNo", id));
    assertThat(created).hasStatus(HttpStatus.CREATED);
    String publicId = read(created, "$.publicId");

    source.rows.set(0, row(id, "폐업 예정 식당 " + id, false, Instant.parse("2026-12-02T00:00:00Z")));
    LicenseSyncService.Result result = sync(source);

    assertThat(result.updated()).isEqualTo(1);
    assertThat(result.closed()).isEqualTo(1);
    Map<String, Object> event =
        jdbc.queryForMap(
            "select e.status, e.source, e.observed_on, e.sync_run_id, p.status as place_status"
                + " from app.place_status_events e join app.places p on p.id = e.place_id"
                + " where p.public_id = ? order by e.id desc limit 1",
            publicId);
    assertThat(event.get("status")).isEqualTo("closed");
    assertThat(event.get("source")).isEqualTo("license");
    assertThat(event.get("observed_on").toString()).isEqualTo("2026-12-01");
    assertThat(event.get("sync_run_id")).isEqualTo(result.runId());
    assertThat(event.get("place_status")).isEqualTo("closed");
  }

  @Test
  void aNewLicenseNextToAManualPlaceWithTheSameNameBecomesACandidate() {
    FakeSource source = new FakeSource();
    String id = mgmtNo();
    String name = "후보 식당 " + id;
    String other = mgmtNo();
    source.rows.add(row(id, name, true, Instant.parse("2026-11-01T00:00:00Z")));
    source.rows.add(row(other, "다른 후보 " + other, true, Instant.parse("2026-11-01T00:00:00Z")));
    sync(source);
    String manual = manualPlaceAtLicense(id, name);
    String rejected = manualPlaceAtLicense(other, "다른 후보 " + other);

    source.rows.set(0, row(id, name, true, Instant.parse("2026-12-03T00:00:00Z")));
    source.rows.set(1, row(other, "다른 후보 " + other, true, Instant.parse("2026-12-03T00:00:00Z")));
    sync(source);

    MvcTestResult list = api.get("/api/v1/admin/place-license-candidates");
    assertThat(list).hasStatusOk();
    Integer candidate = candidateId(list, id);
    Integer otherCandidate = candidateId(list, other);
    assertThat(candidate).isNotNull();
    assertThat(otherCandidate).isNotNull();

    assertThat(api.post("/api/v1/admin/place-license-candidates/" + candidate + ":link", null))
        .hasStatus(HttpStatus.NO_CONTENT);
    assertThat(
            api.post("/api/v1/admin/place-license-candidates/" + otherCandidate + ":reject", null))
        .hasStatus(HttpStatus.NO_CONTENT);
    assertThat(api.post("/api/v1/admin/place-license-candidates/" + candidate + ":link", null))
        .hasStatus(HttpStatus.CONFLICT);

    assertThat(api.get("/api/v1/admin/places/" + manual))
        .bodyJson()
        .extractingPath("$.source")
        .isEqualTo("license");
    assertThat(api.get("/api/v1/admin/places/" + rejected))
        .bodyJson()
        .extractingPath("$.source")
        .isEqualTo("manual");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from app.admin_audit_logs"
                    + " where target_table = 'place_license_candidates' and target_id = ?",
                Integer.class,
                String.valueOf(candidate)))
        .isEqualTo(1);
  }

  @Test
  void aFailedRunIsRecordedWithoutTheKeyAndAlertsOperators() {
    String ops = "ops+" + UUID.randomUUID() + "@example.com";
    jdbc.update(
        "update app.site_settings set value = cast(? as jsonb) where key = 'operator_alert_emails'",
        "{\"recipients\": [\"" + ops + "\"]}");
    FakeSource source = new FakeSource();
    source.failure =
        new IllegalStateException("호출 실패 https://apis.data.go.kr/x?serviceKey=SECRET123&pageNo=1");

    LicenseSyncService.Result result = sync(source);

    assertThat(result.status()).isEqualTo("failed");
    String error =
        jdbc.queryForObject(
            "select error from app.sync_runs where id = ?", String.class, result.runId());
    assertThat(error).contains("serviceKey=***").doesNotContain("SECRET123");
    List<Map<String, Object>> mails =
        jdbc.queryForList(
            "select payload::text as payload from app.mail_outbox"
                + " where to_email = ? and template = 'job_failed'",
            ops);
    assertThat(mails).hasSize(1);
    assertThat(mails.getFirst().get("payload").toString())
        .contains("license")
        .doesNotContain("SECRET123");
  }

  private String manualPlaceAtLicense(String mgmtNo, String name) {
    Map<String, Object> point =
        jdbc.queryForMap(
            "select st_x(geom::geometry) as lng, st_y(geom::geometry) as lat"
                + " from app.license_places where mgmt_no = ?",
            mgmtNo);
    MvcTestResult created =
        api.post(
            "/api/v1/admin/places",
            Map.of(
                "manual",
                Map.of(
                    "name",
                    name,
                    "address",
                    "서울특별시 종로구 세종대로 172",
                    "location",
                    Map.of("longitude", point.get("lng"), "latitude", point.get("lat")),
                    "confirmedNotInLicense",
                    true)));
    assertThat(created).hasStatus(HttpStatus.CREATED);
    return read(created, "$.publicId");
  }

  private static Integer candidateId(MvcTestResult list, String mgmtNo) {
    List<Integer> ids = read(list, "$.items[?(@.licenseMgmtNo == '" + mgmtNo + "')].id");
    return ids.isEmpty() ? null : ids.getFirst();
  }
}
