package com.matfollow.place.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** 공공데이터포털 인허가 조회서비스 호출과 응답 다듬기(설계 문서 F-05 2단계). 원본은 가짜 서버로 바꾼다. */
class DataGoKrLicenseSourceTests {

  static final String PAGE =
      """
      {"response": {"header": {"resultCode": "00", "resultMsg": "NORMAL SERVICE"},
        "body": {"pageNo": 1, "numOfRows": 100, "totalCount": 3,
          "items": {"item": [
            {"MNG_NO": "3000000-101-2020-00001", "BPLC_NM": "을지로 칼국수", "SALS_STTS_CD": "01",
             "SALS_STTS_NM": "영업/정상", "DTL_SALS_STTS_NM": "영업", "LCPMT_YMD": "20200102",
             "ROAD_NM_ADDR": "서울특별시 중구 을지로 100", "LOTNO_ADDR": "서울특별시 중구 을지로2가 1",
             "BZSTAT_SE_NM": "한식", "XCRD": "198912.1234", "YCRD": "451634.5678",
             "DAT_UPDT_PNT": "20261209031500"},
            {"MNG_NO": "3000000-101-2010-00002", "BPLC_NM": "명동 국밥", "SALS_STTS_CD": "03",
             "SALS_STTS_NM": "폐업", "DTL_SALS_STTS_NM": "폐업", "CLSBIZ_YMD": "2026-11-30",
             "ROAD_NM_ADDR": " ", "XCRD": "", "YCRD": "", "DAT_UPDT_PNT": "2026-12-01 10:00:00"},
            {"BPLC_NM": "관리번호 없음"}
          ]}}}}
      """;

  final RestClient.Builder builder = RestClient.builder();
  final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

  DataGoKrLicenseSource source(String key) {
    return new DataGoKrLicenseSource(
        builder,
        new LicenseProperties(
            key,
            "https://apis.example.test/1741000",
            new LicenseProperties.Endpoints("general_restaurants", "rest_restaurants", "bakeries"),
            100,
            Duration.ofDays(3),
            Duration.ofMillis(1)));
  }

  @Test
  void readsAPageAndNormalizesRows() {
    server
        .expect(
            requestTo(
                Matchers.startsWith("https://apis.example.test/1741000/general_restaurants?")))
        .andExpect(queryParam("serviceKey", "a%2Bb%3D%3D"))
        .andExpect(queryParam("pageNo", "2"))
        .andExpect(queryParam("numOfRows", "100"))
        .andExpect(queryParam("returnType", "json"))
        .andRespond(withSuccess(PAGE, MediaType.APPLICATION_JSON));

    LicenseSource.Page page = source("a+b==").fetch("general_restaurant", null, 2);

    server.verify();
    assertThat(page.totalCount()).isEqualTo(3);
    assertThat(page.skipped()).isEqualTo(1);
    assertThat(page.records()).hasSize(2);
    LicenseRecord open = page.records().getFirst();
    assertThat(open.mgmtNo()).isEqualTo("3000000-101-2020-00001");
    assertThat(open.open()).isTrue();
    assertThat(open.statusName()).isEqualTo("영업");
    assertThat(open.categoryName()).isEqualTo("한식");
    assertThat(open.licensedOn()).isEqualTo(LocalDate.of(2020, 1, 2));
    assertThat(open.x()).isEqualTo(198912.1234);
    assertThat(open.sourceUpdatedAt()).isEqualTo(Instant.parse("2026-12-08T18:15:00Z"));
    LicenseRecord closed = page.records().get(1);
    assertThat(closed.open()).isFalse();
    assertThat(closed.closedOn()).isEqualTo(LocalDate.of(2026, 11, 30));
    assertThat(closed.roadAddress()).isNull();
    assertThat(closed.x()).isNull();
    assertThat(closed.sourceUpdatedAt()).isEqualTo(Instant.parse("2026-12-01T01:00:00Z"));
  }

  @Test
  void asksOnlyForRowsChangedSinceTheGivenPoint() {
    server
        .expect(requestTo(Matchers.containsString("DAT_UPDT_PNT")))
        .andExpect(queryParam("cond%5BDAT_UPDT_PNT::GTE%5D", "20261206000000"))
        .andRespond(withSuccess(PAGE, MediaType.APPLICATION_JSON));

    source("key").fetch("general_restaurant", Instant.parse("2026-12-05T15:00:00Z"), 1);

    server.verify();
  }

  @Test
  void retriesServerErrorsThreeTimesThenGivesUpWithoutLeakingTheKey() {
    server
        .expect(ExpectedCount.times(4), requestTo(Matchers.containsString("general_restaurants")))
        .andRespond(withServerError());

    assertThatThrownBy(() -> source("secret-key").fetch("general_restaurant", null, 1))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("general_restaurant 1쪽");
    server.verify();
  }

  @Test
  void treatsAnErrorResultCodeAsAFailure() {
    server
        .expect(ExpectedCount.times(4), requestTo(Matchers.containsString("general_restaurants")))
        .andRespond(
            withSuccess(
                """
                {"response": {"header": {"resultCode": "30", "resultMsg": "SERVICE_KEY_IS_NOT_REGISTERED_ERROR"}}}
                """,
                MediaType.APPLICATION_JSON));

    assertThatThrownBy(() -> source("key").fetch("general_restaurant", null, 1))
        .hasMessageContaining("SERVICE_KEY_IS_NOT_REGISTERED_ERROR");
  }

  @Test
  void refusesAnUnknownServiceCode() {
    assertThatThrownBy(() -> source("key").fetch("pharmacy", null, 1))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
