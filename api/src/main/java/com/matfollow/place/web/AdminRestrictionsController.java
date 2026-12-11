package com.matfollow.place.web;

import com.matfollow.place.application.RestrictionService;
import com.matfollow.place.application.RestrictionService.NewRestriction;
import com.matfollow.place.persistence.RestrictionRow;
import com.matfollow.shared.security.AdminActor;
import com.matfollow.shared.security.Permission;
import com.matfollow.shared.security.RequiresPermission;
import com.matfollow.shared.web.ApiVersions;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 노출 조치 API(API 명세서 9.4, FR-ADMIN-22, 설계 문서 F-06). */
@RestController
class AdminRestrictionsController {

  private final RestrictionService restrictions;

  AdminRestrictionsController(RestrictionService restrictions) {
    this.restrictions = restrictions;
  }

  record Restriction(
      long id,
      @Schema(description = "ranking_excluded(순위 제외)·reviews_closed(리뷰 닫기, Phase 2)·hidden(숨김)")
          String kind,
      @Schema(description = "공통 코드 restriction_reason") String reasonCode,
      @Nullable Long inquiryId,
      Instant startsAt,
      @Schema(description = "없으면 기간 없음") @Nullable Instant endsAt,
      @Schema(description = "지금 유효한지") boolean active,
      @Nullable String approvedBy,
      @Nullable String endedBy) {}

  record RestrictionReason(String code, String label) {}

  record RestrictionList(
      List<Restriction> items,
      @Schema(description = "고를 수 있는 사유(공통 코드 restriction_reason)")
          List<RestrictionReason> reasons) {}

  record RestrictionRequest(
      @NotBlank @Size(max = 30) String kind,
      @NotBlank @Size(max = 30) String reasonCode,
      @Schema(description = "비우면 지금부터") @Nullable Instant startsAt,
      @Schema(description = "숨김은 90일 이내. 기간 없는 숨김은 privacy·safety·legal·evidence_gone 사유만")
          @Nullable Instant endsAt,
      @Schema(description = "관련 문의 번호") @Positive @Nullable Long inquiryId) {}

  @GetMapping(path = "/admin/places/{publicId}/restrictions", version = ApiVersions.V1)
  @RequiresPermission(Permission.RESTRICTION_READ)
  ResponseEntity<RestrictionList> list(@PathVariable String publicId) {
    Instant now = Instant.now();
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(
            new RestrictionList(
                restrictions.list(publicId).stream().map(row -> view(row, now)).toList(),
                restrictions.reasons().stream()
                    .map(reason -> new RestrictionReason(reason.code(), reason.label()))
                    .toList()));
  }

  @PostMapping(path = "/admin/places/{publicId}/restrictions", version = ApiVersions.V1)
  @RequiresPermission(Permission.RESTRICTION_APPLY)
  ResponseEntity<Restriction> apply(
      @PathVariable String publicId,
      @Valid @RequestBody RestrictionRequest body,
      HttpServletRequest request) {
    RestrictionRow row =
        restrictions.apply(
            AdminActor.require(request),
            publicId,
            new NewRestriction(
                body.kind(), body.reasonCode(), body.startsAt(), body.endsAt(), body.inquiryId()));
    return ResponseEntity.status(201)
        .cacheControl(CacheControl.noStore())
        .body(view(row, Instant.now()));
  }

  /** 일찍 끝내기. */
  @PostMapping(path = "/admin/place-restrictions/{id}:end", version = ApiVersions.V1)
  @RequiresPermission(Permission.RESTRICTION_APPLY)
  ResponseEntity<Restriction> end(@PathVariable long id, HttpServletRequest request) {
    RestrictionRow row = restrictions.end(AdminActor.require(request), id);
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(view(row, Instant.now()));
  }

  private static Restriction view(RestrictionRow row, Instant now) {
    boolean active =
        !row.startsAt().isAfter(now) && (row.endsAt() == null || row.endsAt().isAfter(now));
    return new Restriction(
        row.id(),
        row.kind(),
        row.reasonCode(),
        row.inquiryId(),
        row.startsAt(),
        row.endsAt(),
        active,
        row.approvedByPublicId(),
        row.endedByPublicId());
  }
}
