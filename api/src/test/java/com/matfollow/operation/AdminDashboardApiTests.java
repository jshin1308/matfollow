package com.matfollow.operation;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.ApiTest;
import com.matfollow.operation.application.DashboardService;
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

/** 운영 대시보드·정기 작업·매일 요약 메일(FR-ADMIN-01·20, FR-OPS). */
@ApiTest
class AdminDashboardApiTests {

  @Autowired MockMvcTester mvc;
  @Autowired OperatorLogins logins;
  @Autowired JdbcTemplate jdbc;
  @Autowired DashboardService dashboard;

  AdminApi api;

  @BeforeEach
  void login() {
    api = AdminApi.owner(mvc, logins);
  }

  @Test
  void dashboardCountsTodayWorkAndServiceLevels() {
    MvcTestResult result = api.get("/api/v1/admin/dashboard");

    assertThat(result).hasStatusOk();
    assertThat(result.getResponse().getHeader("Cache-Control")).contains("no-store");
    assertThat(result).bodyJson().extractingPath("$.todo.intakeWaiting").isInstanceOf(Number.class);
    assertThat(result).bodyJson().extractingPath("$.todo.failedMails").isInstanceOf(Number.class);
    assertThat(result)
        .bodyJson()
        .extractingPath("$.serviceLevels.closureOverdue")
        .isInstanceOf(Number.class);
    assertThat(result).bodyJson().extractingPath("$.metrics.placeViews").isInstanceOf(Number.class);
  }

  @Test
  void runningTheLicenseJobWithoutAKeyIsRefusedAndUnknownJobsAreNotFound() {
    assertThat(api.post("/api/v1/admin/jobs/license:run", null))
        .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
    assertThat(api.post("/api/v1/admin/jobs/backup:run", null)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(api.get("/api/v1/admin/sync-runs")).hasStatusOk();
  }

  @Test
  void dailySummaryGoesToEveryOperatorAlertAddress() {
    String ops = "daily+" + UUID.randomUUID() + "@example.com";
    jdbc.update(
        "update app.site_settings set value = cast(? as jsonb) where key = 'operator_alert_emails'",
        "{\"recipients\": [\"" + ops + "\"]}");

    dashboard.sendDailySummary();

    List<Map<String, Object>> mails =
        jdbc.queryForList(
            "select payload::text as payload from app.mail_outbox"
                + " where to_email = ? and template = 'daily_summary'",
            ops);
    assertThat(mails).hasSize(1);
    assertThat(mails.getFirst().get("payload").toString()).contains("intakeWaiting");
  }
}
