package com.matfollow.content;

import static com.matfollow.support.AdminApi.read;
import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import com.matfollow.support.AdminApi;
import com.matfollow.support.OperatorLogins;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** 일괄 등록(FR-ADMIN-13, TC-ADMIN-023): 정상 행은 근거 초안, 오류 행은 줄 번호와 이유. */
@ApiTest
class AdminImportsApiTests {

  @Autowired MockMvcTester mvc;
  @Autowired OperatorLogins logins;
  @Autowired JdbcTemplate jdbc;

  AdminApi api;

  @BeforeEach
  void login() {
    api = AdminApi.owner(mvc, logins);
  }

  static MockMultipartFile csv(String text, Charset charset) {
    return new MockMultipartFile("file", "입력.csv", "text/csv", text.getBytes(charset));
  }

  MvcTestResult awaitDone(String location) throws InterruptedException {
    for (int i = 0; i < 100; i++) {
      MvcTestResult run = api.get(location);
      if (!"running".equals(read(run, "$.status"))) {
        return run;
      }
      Thread.sleep(100);
    }
    throw new AssertionError("일괄 등록이 10초 안에 끝나지 않았습니다.");
  }

  @Test
  void registersGoodRowsAsDraftsAndReportsBadRowsByLine() throws InterruptedException {
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    String handle = "bulk" + suffix;
    assertThat(
            api.post("/api/v1/admin/channels", Map.of("name", "일괄 채널 " + suffix, "handle", handle)))
        .hasStatus(HttpStatus.CREATED);
    String ours = "일괄식당" + suffix;
    assertThat(
            api.post(
                "/api/v1/admin/places",
                Map.of(
                    "manual",
                    Map.of(
                        "name",
                        ours,
                        "address",
                        "서울특별시 마포구 양화로 45",
                        "location",
                        Map.of("longitude", 126.91, "latitude", 37.55),
                        "confirmedNotInLicense",
                        true))))
        .hasStatus(HttpStatus.CREATED);
    String licensed = "을지로일괄" + suffix;
    jdbc.update(
        """
        insert into app.license_places
          (mgmt_no, service_code, name, road_address, is_open, status_name, geom, synced_at)
        values (?, 'general_restaurant', ?, '서울특별시 중구 을지로 99', true, '영업',
                st_setsrid(st_makepoint(126.99, 37.566), 4326)::geography, now())
        """,
        "T-" + suffix,
        licensed);
    String video = "https://youtu.be/" + AdminContentApiTests.videoId();

    String file =
        "﻿영상 주소,채널,게시일,상호,주소,장면 시각,메뉴,광고 표시,메모\n"
            + video
            + ",@"
            + handle
            + ",2026.11.01,"
            + ours
            + ",마포구 양화로 45,1:35,\"골뱅이, 계란말이\",Y,첫 행\n"
            + video
            + ",@"
            + handle
            + ",2026-11-01,"
            + licensed
            + ",중구 을지로 99,,,,\n"
            + video
            + ",@"
            + handle
            + ",2026-11-01,"
            + ours
            + ",마포구 양화로 45,,,,\n"
            + "https://vimeo.com/1,@"
            + handle
            + ",2026-11-01,"
            + ours
            + ",마포구 양화로 45,,,,\n"
            + ",,,,,,,,\n"
            + "https://youtu.be/"
            + AdminContentApiTests.videoId()
            + ",없는채널,2026-11-01,"
            + ours
            + ",마포구 양화로 45,,,,\n"
            + "https://youtu.be/"
            + AdminContentApiTests.videoId()
            + ",@"
            + handle
            + ",2026-11-01,없는식당,마포구 양화로 45,,,,\n";

    MvcTestResult accepted = api.upload("/api/v1/admin/imports", csv(file, StandardCharsets.UTF_8));
    assertThat(accepted).hasStatus(HttpStatus.ACCEPTED);
    assertThat(accepted).bodyJson().extractingPath("$.totalRows").isEqualTo(6);
    String location = accepted.getResponse().getHeader("Location");
    assertThat(location).startsWith("/api/v1/admin/imports/");

    MvcTestResult done = awaitDone(location);
    assertThat(done).bodyJson().extractingPath("$.status").isEqualTo("done");
    assertThat(done).bodyJson().extractingPath("$.doneRows").isEqualTo(6);
    assertThat(done).bodyJson().extractingPath("$.failedRows").isEqualTo(3);
    assertThat(done).bodyJson().extractingPath("$.rows[0].rowNo").isEqualTo(2);
    assertThat(done).bodyJson().extractingPath("$.rows[0].status").isEqualTo("created");
    assertThat(done).bodyJson().extractingPath("$.rows[1].status").isEqualTo("created");
    assertThat(done).bodyJson().extractingPath("$.rows[2].status").isEqualTo("skipped");
    assertThat(done).bodyJson().extractingPath("$.rows[3].status").isEqualTo("failed");
    // 빈 줄(6행)은 건너뛰고 줄 번호는 스프레드시트와 같다
    assertThat(done).bodyJson().extractingPath("$.rows[4].rowNo").isEqualTo(7);
    assertThat(done).bodyJson().extractingPath("$.rows[4].message").asString().contains("채널");
    assertThat(done).bodyJson().extractingPath("$.rows[5].message").asString().contains("가게");

    String mediaId = read(done, "$.rows[0].mediaPublicId");
    MvcTestResult media = api.get("/api/v1/admin/media-items/" + mediaId);
    assertThat(media).bodyJson().extractingPath("$.sponsored").isEqualTo(true);
    assertThat(media).bodyJson().extractingPath("$.visits.length()").isEqualTo(2);
    assertThat(media).bodyJson().extractingPath("$.visits[0].status").isEqualTo("draft");
    assertThat(media).bodyJson().extractingPath("$.visits[0].sceneSec").isEqualTo(95);
    assertThat(media).bodyJson().extractingPath("$.visits[0].menus.length()").isEqualTo(2);
    // 인허가 식당은 가게로 등록돼 연결된다
    assertThat(
            jdbc.queryForObject(
                "select count(*) from app.places where license_mgmt_no = ?",
                Integer.class,
                "T-" + suffix))
        .isEqualTo(1);
  }

  @Test
  void rejectsFilesThatAreNotTheUtf8Template() {
    String file = "영상 주소,채널,게시일,상호,주소\nhttps://youtu.be/aaaaaaaaaaa,a,2026-11-01,b,서울 마포구 양화로 45\n";
    MvcTestResult cp949 = api.upload("/api/v1/admin/imports", csv(file, Charset.forName("MS949")));
    assertThat(cp949).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(AdminApi.body(cp949)).contains("UTF-8");

    MvcTestResult missing =
        api.upload(
            "/api/v1/admin/imports",
            csv("영상 주소,상호\nhttps://youtu.be/aaaaaaaaaaa,b\n", StandardCharsets.UTF_8));
    assertThat(missing).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(AdminApi.body(missing)).contains("채널", "게시일", "주소");
  }
}
