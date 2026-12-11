package com.matfollow.operation.application;

import com.matfollow.operation.mail.MailQueue;
import com.matfollow.operation.persistence.DashboardMapper;
import com.matfollow.operation.persistence.DashboardRow;
import com.matfollow.place.LicenseSyncFailed;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 대시보드(FR-ADMIN-23)와 운영자 알림 메일: 매일 08:00(서울) 오늘 할 일 요약, 정기 작업 실패 알림(FR-DATA-02, NFR-OPS-02). */
@Service
public class DashboardService {

  private static final Logger log = LoggerFactory.getLogger(DashboardService.class);
  private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

  private final DashboardMapper dashboard;
  private final MailQueue mails;

  public DashboardService(DashboardMapper dashboard, MailQueue mails) {
    this.dashboard = dashboard;
    this.mails = mails;
  }

  @Transactional(readOnly = true)
  public DashboardRow summary() {
    return dashboard.summary();
  }

  /** 오늘 할 일 요약 메일. 받을 주소가 없으면 넣지 않는다. 넣은 수. */
  @Scheduled(cron = "${matfollow.mail.daily-summary-cron:0 0 8 * * *}", zone = "Asia/Seoul")
  @Transactional
  public int sendDailySummary() {
    DashboardRow row = dashboard.summary();
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("date", LocalDate.now(SEOUL).toString());
    payload.put("intakeWaiting", row.intakeWaiting());
    payload.put("overdueInquiries", row.overdueInquiries());
    payload.put("overduePrivacy", row.overduePrivacy());
    payload.put("closureCandidates", row.closureCandidates());
    payload.put("licenseCandidates", row.licenseCandidates());
    payload.put("staleVerifications", row.staleVerifications());
    payload.put("brokenLinks", row.brokenLinks());
    payload.put("failedJobs", row.failedJobs());
    payload.put("failedMails", row.failedMails());
    int queued = mails.alertOperators("daily_summary", payload);
    log.info("오늘 할 일 요약 메일을 {}통 넣었습니다.", queued);
    return queued;
  }

  /** 정기 작업 실패 알림. 실패 기록은 작업이 이미 남겼다. */
  @EventListener
  @Transactional
  public void onJobFailed(LicenseSyncFailed event) {
    mails.alertOperators(
        "job_failed",
        Map.of(
            "job", event.job(),
            "startedAt", event.startedAt().atZone(SEOUL).toLocalDateTime().toString(),
            "error", event.error()));
  }
}
