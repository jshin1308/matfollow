package com.matfollow.place.web;

import com.matfollow.place.application.LicenseCandidateService;
import com.matfollow.place.application.LicenseJobs;
import com.matfollow.place.application.LicenseSyncService;
import com.matfollow.place.persistence.LicenseCandidateRow;
import com.matfollow.place.persistence.SyncRunRow;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.security.AdminActor;
import com.matfollow.shared.security.Permission;
import com.matfollow.shared.security.RequiresPermission;
import com.matfollow.shared.web.ApiVersions;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** 인허가 연결 후보(FR-ADMIN-17)와 정기 작업(FR-ADMIN-28) API(API 명세서 9.4·9.6). */
@RestController
class AdminLicenseController {

  private static final int CANDIDATE_LIMIT = 100;
  private static final int RUN_LIMIT = 50;

  private final LicenseCandidateService candidates;
  private final LicenseJobs jobs;

  AdminLicenseController(LicenseCandidateService candidates, LicenseJobs jobs) {
    this.candidates = candidates;
    this.jobs = jobs;
  }

  /** 직접 등록 가게와 같은 곳으로 보이는 인허가. */
  record LicenseCandidate(
      long id,
      String placePublicId,
      String placeName,
      String placeAddress,
      String licenseMgmtNo,
      String licenseName,
      @Nullable String licenseAddress,
      boolean licenseOpen,
      @Schema(description = "same_name_within_50m: 상호 검색 키가 같고 50m 안") @Nullable String matchReason,
      Instant createdAt) {}

  record LicenseCandidateList(List<LicenseCandidate> items) {}

  /** 정기 작업 한 번의 실행 기록. */
  record JobRun(
      long id,
      @Schema(description = "license·juso·map_tiles·backup·link_check") String job,
      Instant startedAt,
      @Nullable Instant finishedAt,
      @Schema(description = "running·ok·failed") String status,
      @Nullable Integer insertedCount,
      @Nullable Integer updatedCount,
      @Nullable Integer closedCount,
      @Nullable String error) {}

  record JobRunList(List<JobRun> items) {}

  record JobRunStarted(long runId) {}

  @GetMapping(path = "/admin/place-license-candidates", version = ApiVersions.V1)
  @RequiresPermission(Permission.PLACE_READ)
  ResponseEntity<LicenseCandidateList> listCandidates() {
    return noStore()
        .body(
            new LicenseCandidateList(
                candidates.pending(CANDIDATE_LIMIT).stream()
                    .map(AdminLicenseController::candidate)
                    .toList()));
  }

  /** 후보를 연결한다. 그 가게가 인허가 가게가 되어 그때부터 폐업이 자동 반영된다. */
  @PostMapping(path = "/admin/place-license-candidates/{id}:link", version = ApiVersions.V1)
  @RequiresPermission(Permission.PLACE_EDIT)
  ResponseEntity<Void> link(@PathVariable long id, HttpServletRequest request) {
    candidates.link(AdminActor.require(request), id);
    return ResponseEntity.noContent().build();
  }

  /** 다른 가게로 판정한다. 다시 후보로 올리지 않는다. */
  @PostMapping(path = "/admin/place-license-candidates/{id}:reject", version = ApiVersions.V1)
  @RequiresPermission(Permission.PLACE_EDIT)
  ResponseEntity<Void> reject(@PathVariable long id, HttpServletRequest request) {
    candidates.reject(AdminActor.require(request), id);
    return ResponseEntity.noContent().build();
  }

  @GetMapping(path = "/admin/sync-runs", version = ApiVersions.V1)
  @RequiresPermission(Permission.JOB_READ)
  ResponseEntity<JobRunList> listJobRuns() {
    return noStore()
        .body(
            new JobRunList(
                candidates.recentRuns(RUN_LIMIT).stream()
                    .map(AdminLicenseController::run)
                    .toList()));
  }

  /** 정기 작업을 지금 다시 실행한다. Phase 1은 인허가 동기화({@code license})만. 작업은 뒤에서 돈다. */
  @PostMapping(path = "/admin/jobs/{job}:run", version = ApiVersions.V1)
  @RequiresPermission(Permission.JOB_RUN)
  ResponseEntity<JobRunStarted> runJob(@PathVariable String job) {
    if (!LicenseSyncService.JOB.equals(job)) {
      throw new ApiException(ProblemCode.NOT_FOUND, "다시 실행할 수 있는 작업이 아닙니다: " + job);
    }
    return ResponseEntity.accepted()
        .cacheControl(CacheControl.noStore())
        .body(new JobRunStarted(jobs.runNow()));
  }

  private static LicenseCandidate candidate(LicenseCandidateRow row) {
    return new LicenseCandidate(
        row.id(),
        row.placePublicId(),
        row.placeName(),
        row.placeAddress(),
        row.mgmtNo(),
        row.licenseName(),
        row.licenseAddress(),
        row.licenseOpen(),
        row.matchReason(),
        row.createdAt());
  }

  private static JobRun run(SyncRunRow row) {
    return new JobRun(
        row.id(),
        row.job(),
        row.startedAt(),
        row.finishedAt(),
        row.status(),
        row.insertedCount(),
        row.updatedCount(),
        row.closedCount(),
        row.error());
  }

  private static ResponseEntity.BodyBuilder noStore() {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore());
  }
}
