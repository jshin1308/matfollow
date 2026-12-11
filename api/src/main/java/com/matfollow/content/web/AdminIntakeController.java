package com.matfollow.content.web;

import com.matfollow.content.application.IntakeService;
import com.matfollow.content.persistence.IntakeRow;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.security.AdminActor;
import com.matfollow.shared.security.Permission;
import com.matfollow.shared.security.RequiresPermission;
import com.matfollow.shared.web.ApiVersions;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 입력 대기열 API(API 명세서 9.3, FR-ADMIN-05). 휴대폰 공유·붙여넣기로 링크를 넣고, 입력할 사람이 "입력 중"으로 잡는다. 잡은 표시는 30분이 지나면
 * 풀린 것으로 본다. 대기열 항목은 짧은 작업 표시라 {@code If-Match} 대신 상태 확인으로 충돌을 막는다.
 */
@RestController
class AdminIntakeController {

  private static final Set<String> STATUSES =
      Set.of("waiting", "in_progress", "published", "skipped");

  private final IntakeService intake;

  AdminIntakeController(IntakeService intake) {
    this.intake = intake;
  }

  record IntakeItem(
      long id,
      String url,
      @Nullable String platformCode,
      @Nullable String externalId,
      @Schema(description = "waiting·in_progress·published·skipped") String status,
      @Schema(description = "admin(운영자)·member(회원 제보)") String source,
      @Schema(description = "넣은 운영자의 공개 번호") String submittedBy,
      @Schema(description = "입력 중인 운영자(30분이 지나면 비움)") @Nullable Claim claimedBy,
      @Schema(description = "등록한 콘텐츠의 공개 번호") @Nullable String mediaPublicId,
      Instant createdAt) {}

  record Claim(String publicId, @Nullable String nickname, Instant claimedAt) {}

  record IntakeList(List<IntakeItem> items, String nextPageToken) {}

  record AddRequest(
      @Schema(description = "영상 주소(유튜브 watch·youtu.be·shorts·live)") @NotBlank @Size(max = 500)
          String url) {}

  record IntakeSkipRequest(
      @Schema(description = "공통 코드 skip_reason") @NotBlank @Size(max = 30) String reason) {}

  @GetMapping(path = "/admin/intake-items", version = ApiVersions.V1)
  @RequiresPermission(Permission.INTAKE_READ)
  ResponseEntity<IntakeList> listIntake(
      @Parameter(description = "waiting·in_progress·published·skipped. 없으면 모두")
          @RequestParam(required = false)
          @Nullable String status,
      @RequestParam(required = false) @Nullable Integer pageSize,
      @RequestParam(required = false) @Nullable String pageToken) {
    if (status != null && !STATUSES.contains(status)) {
      throw new ApiException(
          ProblemCode.VALIDATION_FAILED, "status는 waiting·in_progress·published·skipped입니다.");
    }
    var page = intake.list(status, pageSize, pageToken);
    return noStore()
        .body(
            new IntakeList(
                page.items().stream().map(AdminIntakeController::item).toList(),
                page.nextPageToken()));
  }

  /** 링크 넣기. 이미 대기 중이거나 등록된 영상이면 409 {@code ALREADY_EXISTS}. */
  @PostMapping(path = "/admin/intake-items", version = ApiVersions.V1)
  @RequiresPermission(Permission.INTAKE_CREATE)
  ResponseEntity<IntakeItem> addIntake(
      @Valid @RequestBody AddRequest body, HttpServletRequest request) {
    IntakeRow row = intake.add(AdminActor.require(request), body.url().strip());
    return ResponseEntity.created(URI.create(request.getRequestURI() + "/" + row.id()))
        .cacheControl(CacheControl.noStore())
        .body(item(row));
  }

  /** 입력 시작. 다른 운영자가 30분 안에 잡았으면 409 {@code STATE_CONFLICT}. */
  @PostMapping(path = "/admin/intake-items/{id}:claim", version = ApiVersions.V1)
  @RequiresPermission(Permission.MEDIA_EDIT)
  ResponseEntity<IntakeItem> claim(@PathVariable long id, HttpServletRequest request) {
    return noStore().body(item(intake.claim(AdminActor.require(request), id)));
  }

  @PostMapping(path = "/admin/intake-items/{id}:release", version = ApiVersions.V1)
  @RequiresPermission(Permission.MEDIA_EDIT)
  ResponseEntity<IntakeItem> release(@PathVariable long id, HttpServletRequest request) {
    return noStore().body(item(intake.release(AdminActor.require(request), id)));
  }

  @PostMapping(path = "/admin/intake-items/{id}:skip", version = ApiVersions.V1)
  @RequiresPermission(Permission.MEDIA_EDIT)
  ResponseEntity<IntakeItem> skip(
      @PathVariable long id,
      @Valid @RequestBody IntakeSkipRequest body,
      HttpServletRequest request) {
    return noStore().body(item(intake.skip(AdminActor.require(request), id, body.reason())));
  }

  private static ResponseEntity.BodyBuilder noStore() {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore());
  }

  private static IntakeItem item(IntakeRow row) {
    return new IntakeItem(
        row.id(),
        row.url(),
        row.platformCode(),
        row.externalId(),
        row.status(),
        row.source(),
        row.submittedByPublicId(),
        row.claimedByPublicId() == null || row.claimedAt() == null
            ? null
            : new Claim(row.claimedByPublicId(), row.claimedByNickname(), row.claimedAt()),
        row.mediaPublicId(),
        row.createdAt());
  }
}
