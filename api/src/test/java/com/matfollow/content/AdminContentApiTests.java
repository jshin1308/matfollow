package com.matfollow.content;

import static com.matfollow.support.AdminApi.etag;
import static com.matfollow.support.AdminApi.read;
import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import com.matfollow.support.AdminApi;
import com.matfollow.support.OperatorLogins;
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

/** 관리자 콘텐츠 입력 API(FR-ADMIN-05~14·16, API 명세서 9.3). */
@ApiTest
class AdminContentApiTests {

  private static final String ALPHABET =
      "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_-";

  @Autowired MockMvcTester mvc;
  @Autowired OperatorLogins logins;
  @Autowired JdbcTemplate jdbc;

  AdminApi api;

  @BeforeEach
  void login() {
    api = AdminApi.owner(mvc, logins);
  }

  /** 시험마다 겹치지 않는 유튜브 영상 번호(11자). */
  static String videoId() {
    var random = ThreadLocalRandom.current();
    var id = new StringBuilder();
    for (int i = 0; i < 11; i++) {
      id.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
    }
    return id.toString();
  }

  String person(String name) {
    MvcTestResult created = api.post("/api/v1/admin/people", Map.of("name", name));
    assertThat(created).hasStatus(HttpStatus.CREATED);
    return read(created, "$.publicId");
  }

  long channel(String name) {
    MvcTestResult created = api.post("/api/v1/admin/channels", Map.of("name", name));
    assertThat(created).hasStatus(HttpStatus.CREATED);
    return ((Number) read(created, "$.id")).longValue();
  }

  long program(long channelId, String name) {
    MvcTestResult created =
        api.post("/api/v1/admin/programs", Map.of("channelId", channelId, "name", name));
    assertThat(created).hasStatus(HttpStatus.CREATED);
    return ((Number) read(created, "$.id")).longValue();
  }

  String place(String name) {
    MvcTestResult created =
        api.post(
            "/api/v1/admin/places",
            Map.of(
                "manual",
                Map.of(
                    "name",
                    name,
                    "address",
                    "서울특별시 마포구 양화로 " + ThreadLocalRandom.current().nextInt(1, 999),
                    "location",
                    Map.of(
                        "longitude",
                        126.9 + ThreadLocalRandom.current().nextDouble(0.05),
                        "latitude",
                        37.55),
                    "confirmedNotInLicense",
                    true)));
    assertThat(created).hasStatus(HttpStatus.CREATED);
    return read(created, "$.publicId");
  }

  MvcTestResult createMedia(String url, long channelId, Long programId) {
    Map<String, Object> body = new HashMap<>();
    body.put("url", url);
    body.put("channelId", channelId);
    body.put("programId", programId);
    body.put("title", "을지로 노포 탐방");
    body.put("publishedOn", "2026-11-01");
    body.put("sponsored", false);
    return api.post("/api/v1/admin/media-items", body);
  }

  static Map<String, Object> fullChecklist() {
    return Map.of(
        "placeIdentified", true,
        "sponsorshipChecked", true,
        "domestic", true,
        "noConflict", true,
        "originalSourceChecked", true);
  }

  @Test
  void managesPeopleChannelsAndProgramHostsWithEtags() {
    String host = person("김먹방");
    MvcTestResult fetched = api.get("/api/v1/admin/people/" + host);
    assertThat(fetched).hasStatusOk();
    assertThat(fetched).bodyJson().extractingPath("$.slug").isEqualTo("김먹방");

    MvcTestResult renamed =
        api.patch("/api/v1/admin/people/" + host, Map.of("name", "김먹방 TV"), etag(fetched));
    assertThat(renamed).hasStatusOk();
    assertThat(renamed).bodyJson().extractingPath("$.name").isEqualTo("김먹방 TV");
    // 예전 ETag로 고치면 412
    assertThat(api.patch("/api/v1/admin/people/" + host, Map.of("name", "x"), etag(fetched)))
        .hasStatus(HttpStatus.PRECONDITION_FAILED);

    MvcTestResult channel =
        api.post(
            "/api/v1/admin/channels",
            Map.of(
                "name",
                "먹방 채널",
                "externalId",
                "UC"
                    + "a".repeat(10)
                    + UUID.randomUUID().toString().substring(0, 12).replace("-", "b"),
                "handle",
                "먹방채널" + ThreadLocalRandom.current().nextInt(1000),
                "ownerPersonId",
                host));
    assertThat(channel).hasStatus(HttpStatus.CREATED);
    assertThat(channel).bodyJson().extractingPath("$.owner.publicId").isEqualTo(host);
    long channelId = ((Number) read(channel, "$.id")).longValue();
    String externalId = read(channel, "$.externalId");
    // 같은 채널 ID는 한 번만
    assertThat(
            api.post("/api/v1/admin/channels", Map.of("name", "다른 이름", "externalId", externalId)))
        .hasStatus(HttpStatus.CONFLICT);
    // 핸들에 @를 넣으면 400
    assertThat(api.post("/api/v1/admin/channels", Map.of("name", "x", "handle", "@abc")))
        .hasStatus(HttpStatus.BAD_REQUEST);

    long programId = program(channelId, "노포 탐방");
    MvcTestResult program = api.get("/api/v1/admin/programs/" + programId);
    MvcTestResult hosts =
        api.put(
            "/api/v1/admin/programs/" + programId + "/hosts",
            Map.of("personIds", List.of(host)),
            etag(program));
    assertThat(hosts).hasStatusOk();
    assertThat(hosts).bodyJson().extractingPath("$.hosts[0].publicId").isEqualTo(host);
    // 없는 출연자는 422
    assertThat(
            api.put(
                "/api/v1/admin/programs/" + programId + "/hosts",
                Map.of("personIds", List.of("zzzzzzzzzz")),
                etag(hosts)))
        .hasStatus(HttpStatus.UNPROCESSABLE_ENTITY);

    MvcTestResult list = api.get("/api/v1/admin/programs?channelId=" + channelId);
    assertThat(list).bodyJson().extractingPath("$.items.length()").isEqualTo(1);

    // 지우면 목록의 휴지통에서 보인다
    MvcTestResult current = api.get("/api/v1/admin/people/" + host);
    assertThat(api.delete("/api/v1/admin/people/" + host, null))
        .hasStatus(HttpStatus.PRECONDITION_REQUIRED);
    assertThat(api.delete("/api/v1/admin/people/" + host, etag(current)))
        .hasStatus(HttpStatus.NO_CONTENT);
    MvcTestResult trash = api.get("/api/v1/admin/people?deleted=true&q=" + "김먹방");
    assertThat(trash).bodyJson().extractingPath("$.items[0].publicId").isEqualTo(host);
  }

  @Test
  void registersAVideoOnceWithProgramHostsAndAttachesTheQueuedLink() {
    String host = person("박노포");
    long channelId = channel("노포 채널");
    long programId = program(channelId, "주말 노포");
    MvcTestResult program = api.get("/api/v1/admin/programs/" + programId);
    api.put(
        "/api/v1/admin/programs/" + programId + "/hosts",
        Map.of("personIds", List.of(host)),
        etag(program));

    String id = videoId();
    MvcTestResult queued =
        api.post("/api/v1/admin/intake-items", Map.of("url", "https://youtu.be/" + id + "?t=30"));
    assertThat(queued).hasStatus(HttpStatus.CREATED);
    assertThat(queued).bodyJson().extractingPath("$.status").isEqualTo("waiting");
    long intakeId = ((Number) read(queued, "$.id")).longValue();
    // 같은 영상은 대기열에 한 번만
    assertThat(
            api.post(
                "/api/v1/admin/intake-items",
                Map.of("url", "https://www.youtube.com/watch?v=" + id)))
        .hasStatus(HttpStatus.CONFLICT);

    MvcTestResult created = createMedia("https://m.youtube.com/shorts/" + id, channelId, programId);
    assertThat(created).hasStatus(HttpStatus.CREATED);
    assertThat(created)
        .bodyJson()
        .extractingPath("$.url")
        .isEqualTo("https://www.youtube.com/watch?v=" + id);
    assertThat(created).bodyJson().extractingPath("$.people[0].publicId").isEqualTo(host);
    assertThat(created).bodyJson().extractingPath("$.people[0].role").isEqualTo("host");
    String mediaId = read(created, "$.publicId");

    // 대기열 항목은 이 콘텐츠에 이어지고, 근거를 다 정할 때 끝난다
    MvcTestResult item = api.get("/api/v1/admin/intake-items?status=waiting&pageSize=100");
    assertThat(AdminApi.body(item)).contains("\"mediaPublicId\":\"" + mediaId + "\"");
    assertThat(
            jdbc.queryForObject(
                "select m.public_id from app.intake_queue q join app.media_items m on m.id = q.media_item_id where q.id = ?",
                String.class,
                intakeId))
        .isEqualTo(mediaId);

    // 같은 영상은 한 번만 등록
    MvcTestResult again = createMedia("https://youtu.be/" + id, channelId, null);
    assertThat(again).hasStatus(HttpStatus.CONFLICT);
    assertThat(again).bodyJson().extractingPath("$.code").isEqualTo("MEDIA_ALREADY_EXISTS");
    assertThat(again).bodyJson().extractingPath("$.existing.publicId").isEqualTo(mediaId);
    // 지원하지 않는 주소는 400
    assertThat(createMedia("https://vimeo.com/1234", channelId, null))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("UNSUPPORTED_URL");
    // 다른 채널의 프로그램은 422
    long other = channel("다른 채널");
    assertThat(createMedia("https://youtu.be/" + videoId(), other, programId))
        .hasStatus(HttpStatus.UNPROCESSABLE_ENTITY);

    // 고치기: 광고 표시와 메모
    MvcTestResult patched =
        api.patch(
            "/api/v1/admin/media-items/" + mediaId,
            Map.of("sponsored", true, "sponsorNote", "유료 광고 포함"),
            etag(created));
    assertThat(patched).hasStatusOk();
    assertThat(patched).bodyJson().extractingPath("$.sponsored").isEqualTo(true);
    assertThat(patched).bodyJson().extractingPath("$.programId").isEqualTo((int) programId);

    // 게스트 추가
    String guest = person("손님");
    MvcTestResult people =
        api.put(
            "/api/v1/admin/media-items/" + mediaId + "/people",
            Map.of(
                "people",
                List.of(
                    Map.of("personId", host, "role", "host"),
                    Map.of("personId", guest, "role", "guest"))),
            etag(patched));
    assertThat(people).hasStatusOk();
    assertThat(people).bodyJson().extractingPath("$.people.length()").isEqualTo(2);
  }

  @Test
  void publishesAVisitOnlyWithTheFullChecklistAndClosesTheQueue() {
    long channelId = channel("공개 채널");
    String id = videoId();
    MvcTestResult queued =
        api.post(
            "/api/v1/admin/intake-items", Map.of("url", "https://www.youtube.com/watch?v=" + id));
    long intakeId = ((Number) read(queued, "$.id")).longValue();
    MvcTestResult media = createMedia("https://youtu.be/" + id, channelId, null);
    String mediaId = read(media, "$.publicId");
    String placeA = place("공개 식당 " + UUID.randomUUID());
    String placeB = place("특정 불가 식당 " + UUID.randomUUID());

    MvcTestResult visitA =
        api.post(
            "/api/v1/admin/media-items/" + mediaId + "/visits",
            Map.of("placeId", placeA),
            etag(media));
    assertThat(visitA).hasStatus(HttpStatus.CREATED);
    assertThat(visitA).bodyJson().extractingPath("$.status").isEqualTo("draft");
    assertThat(visitA.getResponse().getHeader("Location")).startsWith("/api/v1/admin/visits/");
    long visitAId = ((Number) read(visitA, "$.id")).longValue();

    // 같은 가게를 다시 연결하면 409
    MvcTestResult reloaded = api.get("/api/v1/admin/media-items/" + mediaId);
    assertThat(
            api.post(
                "/api/v1/admin/media-items/" + mediaId + "/visits",
                Map.of("placeId", placeA),
                etag(reloaded)))
        .hasStatus(HttpStatus.CONFLICT);
    MvcTestResult visitB =
        api.post(
            "/api/v1/admin/media-items/" + mediaId + "/visits",
            Map.of("placeId", placeB),
            etag(reloaded));
    long visitBId = ((Number) read(visitB, "$.id")).longValue();

    MvcTestResult edited =
        api.patch(
            "/api/v1/admin/visits/" + visitAId,
            Map.of("sceneSec", 95, "summary", "을지로 골목 안쪽 2층"),
            etag(visitA));
    assertThat(edited).hasStatusOk();
    assertThat(edited).bodyJson().extractingPath("$.sceneSec").isEqualTo(95);
    MvcTestResult menus =
        api.put(
            "/api/v1/admin/visits/" + visitAId + "/menus",
            Map.of("menus", List.of(Map.of("name", "골뱅이무침"), Map.of("name", "계란말이"))),
            etag(edited));
    assertThat(menus).hasStatusOk();
    assertThat(menus).bodyJson().extractingPath("$.menus[1].name").isEqualTo("계란말이");

    // 체크리스트가 하나라도 빠지면 422
    Map<String, Object> partial = new HashMap<>(fullChecklist());
    partial.put("originalSourceChecked", false);
    assertThat(api.post("/api/v1/admin/visits/" + visitAId + ":publish", partial, etag(menus)))
        .hasStatus(HttpStatus.UNPROCESSABLE_ENTITY);

    MvcTestResult published =
        api.post("/api/v1/admin/visits/" + visitAId + ":publish", fullChecklist(), etag(menus));
    assertThat(published).hasStatusOk();
    assertThat(published).bodyJson().extractingPath("$.status").isEqualTo("published");
    assertThat(api.get("/api/v1/admin/media-items/" + mediaId))
        .bodyJson()
        .extractingPath("$.status")
        .isEqualTo("draft");

    // 남은 근거를 제외하면 입력 끝, 대기열 항목은 공개로 끝난다
    MvcTestResult skipped =
        api.post(
            "/api/v1/admin/visits/" + visitBId + ":skip",
            Map.of("reason", "unidentifiable"),
            etag(visitB));
    assertThat(skipped).hasStatusOk();
    MvcTestResult done = api.get("/api/v1/admin/media-items/" + mediaId);
    assertThat(done).bodyJson().extractingPath("$.status").isEqualTo("done");
    assertThat(done).bodyJson().extractingPath("$.visits.length()").isEqualTo(2);
    assertThat(
            jdbc.queryForObject(
                "select status from app.intake_queue where id = ?", String.class, intakeId))
        .isEqualTo("published");

    // 연결 오류로 해제해도 기록은 남는다
    MvcTestResult unlinked =
        api.post(
            "/api/v1/admin/visits/" + visitAId + ":unlink",
            Map.of("reason", "wrong_link"),
            etag(published));
    assertThat(unlinked).hasStatusOk();
    assertThat(unlinked).bodyJson().extractingPath("$.status").isEqualTo("unlinked");
    assertThat(
            api.post(
                "/api/v1/admin/visits/" + visitAId + ":unlink",
                Map.of("reason", "x"),
                etag(unlinked)))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from app.admin_audit_logs where target_table = 'visits' and target_id = ?",
                Integer.class,
                Long.toString(visitAId)))
        .isGreaterThanOrEqualTo(3);
  }

  @Test
  void skippingAVideoSkipsItsVisitsAndBlocksNewLinks() {
    long channelId = channel("해외 채널");
    MvcTestResult media = createMedia("https://youtu.be/" + videoId(), channelId, null);
    String mediaId = read(media, "$.publicId");
    MvcTestResult visit =
        api.post(
            "/api/v1/admin/media-items/" + mediaId + "/visits",
            Map.of("placeId", place("해외 식당 " + UUID.randomUUID())),
            etag(media));
    long visitId = ((Number) read(visit, "$.id")).longValue();

    MvcTestResult current = api.get("/api/v1/admin/media-items/" + mediaId);
    MvcTestResult skipped =
        api.post(
            "/api/v1/admin/media-items/" + mediaId + ":skip",
            Map.of("reason", "overseas", "note", "도쿄 편"),
            etag(current));
    assertThat(skipped).hasStatusOk();
    assertThat(skipped).bodyJson().extractingPath("$.status").isEqualTo("skipped");
    assertThat(skipped).bodyJson().extractingPath("$.visits[0].status").isEqualTo("skipped");

    String visitEtag = read(skipped, "$.visits[0].etag");
    assertThat(api.post("/api/v1/admin/visits/" + visitId + ":publish", fullChecklist(), visitEtag))
        .hasStatus(HttpStatus.CONFLICT);
    assertThat(
            api.post(
                "/api/v1/admin/media-items/" + mediaId + "/visits",
                Map.of("placeId", place("다른 식당 " + UUID.randomUUID())),
                etag(skipped)))
        .hasStatus(HttpStatus.CONFLICT);
    // 없는 사유는 400
    MvcTestResult other = createMedia("https://youtu.be/" + videoId(), channelId, null);
    assertThat(
            api.post(
                "/api/v1/admin/media-items/" + read(other, "$.publicId") + ":skip",
                Map.of("reason", "bored"),
                etag(other)))
        .hasStatus(HttpStatus.BAD_REQUEST);
  }

  @Test
  void claimsAnIntakeItemForOneOperatorAtATime() {
    MvcTestResult queued =
        api.post("/api/v1/admin/intake-items", Map.of("url", "https://youtu.be/" + videoId()));
    long id = ((Number) read(queued, "$.id")).longValue();

    MvcTestResult claimed = api.post("/api/v1/admin/intake-items/" + id + ":claim", null);
    assertThat(claimed).hasStatusOk();
    assertThat(claimed).bodyJson().extractingPath("$.status").isEqualTo("in_progress");
    assertThat(claimed).bodyJson().extractingPath("$.claimedBy.publicId").isNotNull();

    AdminApi colleague =
        new AdminApi(mvc, logins.twoFactorLogin(mvc, logins.createOperator("operator")));
    assertThat(colleague.post("/api/v1/admin/intake-items/" + id + ":claim", null))
        .hasStatus(HttpStatus.CONFLICT);
    assertThat(colleague.post("/api/v1/admin/intake-items/" + id + ":release", null))
        .hasStatus(HttpStatus.CONFLICT);

    // 30분이 지나면 다른 운영자가 잡을 수 있다
    jdbc.update(
        "update app.intake_queue set claimed_at = now() - interval '31 minutes' where id = ?", id);
    assertThat(colleague.post("/api/v1/admin/intake-items/" + id + ":claim", null)).hasStatusOk();

    MvcTestResult released = colleague.post("/api/v1/admin/intake-items/" + id + ":release", null);
    assertThat(released).bodyJson().extractingPath("$.status").isEqualTo("waiting");
    assertThat(released).bodyJson().extractingPath("$.claimedBy").isNull();

    MvcTestResult skipped =
        api.post("/api/v1/admin/intake-items/" + id + ":skip", Map.of("reason", "not_food"));
    assertThat(skipped).bodyJson().extractingPath("$.status").isEqualTo("skipped");
    assertThat(api.post("/api/v1/admin/intake-items/" + id + ":claim", null))
        .hasStatus(HttpStatus.CONFLICT);
  }
}
