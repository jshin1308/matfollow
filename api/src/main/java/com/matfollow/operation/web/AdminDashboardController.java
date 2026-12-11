package com.matfollow.operation.web;

import com.matfollow.operation.application.DashboardService;
import com.matfollow.operation.persistence.DashboardRow;
import com.matfollow.shared.security.Permission;
import com.matfollow.shared.security.RequiresPermission;
import com.matfollow.shared.web.ApiVersions;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 대시보드 API(API 명세서 9.6, FR-ADMIN-23). 오늘 할 일, 차별점 기준(SLO), 성공 지표를 한 번에 준다. */
@RestController
class AdminDashboardController {

  private final DashboardService dashboard;

  AdminDashboardController(DashboardService dashboard) {
    this.dashboard = dashboard;
  }

  record TodoCounts(
      @Schema(description = "입력 대기열의 대기") int intakeWaiting,
      @Schema(description = "기한 넘긴 문의(개인정보 요청 제외)") int overdueInquiries,
      @Schema(description = "기한 넘긴 개인정보 요청") int overduePrivacy,
      @Schema(description = "인허가로 폐업 판정된 뒤 운영자가 확인하지 않은 가게") int closureCandidates,
      @Schema(description = "인허가 연결 후보(대기)") int licenseCandidates,
      @Schema(description = "공개 근거가 있고 마지막 확인이 180일 넘은 가게") int staleVerifications,
      @Schema(description = "링크 점검에서 비공개·삭제로 나온 콘텐츠") int brokenLinks,
      @Schema(description = "마지막 실행이 실패한 정기 작업") int failedJobs,
      @Schema(description = "보내지 못한 메일") int failedMails) {}

  record ServiceLevels(
      @Schema(description = "폐업 후보 중 3일 넘게 확인하지 않은 곳(목표 0)") int closureOverdue,
      @Schema(description = "최근 28일 새 영상을 게시 48시간 안에 공개한 비율(목표 0.9)")
          @Nullable Double newVideoOnTime,
      @Schema(description = "공개 근거가 있는 가게 중 마지막 확인이 180일 넘은 비율") @Nullable Double staleRatio,
      @Schema(description = "최근 28일 처리한 문의 중 기한 안에 마친 비율(목표 0.9)")
          @Nullable Double inquiryOnTime) {}

  record SuccessMetrics(
      @Schema(description = "최근 28일 가게 페이지 조회") int placeViews,
      @Schema(description = "최근 28일 길찾기·예약 클릭") int actionClicks,
      @Schema(description = "조회 대비 클릭 비율") @Nullable Double actionRatio) {}

  record Dashboard(TodoCounts todo, ServiceLevels serviceLevels, SuccessMetrics metrics) {}

  @GetMapping(path = "/admin/dashboard", version = ApiVersions.V1)
  @RequiresPermission(Permission.DASHBOARD_READ)
  ResponseEntity<Dashboard> dashboard() {
    DashboardRow row = dashboard.summary();
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(
            new Dashboard(
                new TodoCounts(
                    row.intakeWaiting(),
                    row.overdueInquiries(),
                    row.overduePrivacy(),
                    row.closureCandidates(),
                    row.licenseCandidates(),
                    row.staleVerifications(),
                    row.brokenLinks(),
                    row.failedJobs(),
                    row.failedMails()),
                new ServiceLevels(
                    row.closureOverdue(),
                    row.newVideoOnTime(),
                    row.staleRatio(),
                    row.inquiryOnTime()),
                new SuccessMetrics(row.placeViews28d(), row.actionClicks28d(), row.actionRatio())));
  }
}
