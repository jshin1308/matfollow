package com.matfollow.operation.web;

import com.matfollow.operation.application.InquiryAdminService;
import com.matfollow.operation.application.MailOutboxService;
import com.matfollow.operation.persistence.InquiryRow;
import com.matfollow.operation.persistence.MailOutboxRow;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.security.AdminActor;
import com.matfollow.shared.security.Permission;
import com.matfollow.shared.security.RequiresPermission;
import com.matfollow.shared.web.ApiVersions;
import com.matfollow.shared.web.MergePatch;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * 운영자 문의 처리와 메일 발송 상태(API 명세서 9.5·9.6, FR-ADMIN-20·21). 회신 이메일은 가려서 주고, 원문은 사유를 받아 활동 기록에 남긴 뒤 준다.
 * 가게 관계자 확인 기록({@code owner-verifications})은 리뷰 삭제 요청과 함께 Phase 2에 만든다(POL-INQ-05).
 */
@RestController
class AdminInquiriesController {

  private static final Set<String> STATUSES = Set.of("new", "in_progress", "done", "rejected");
  private static final Set<String> MAIL_STATUSES = Set.of("queued", "sent", "failed");
  private static final Set<String> PATCH_FIELDS = Set.of("status", "adminMemo");

  private final InquiryAdminService inquiries;
  private final MailOutboxService mails;

  AdminInquiriesController(InquiryAdminService inquiries, MailOutboxService mails) {
    this.inquiries = inquiries;
    this.mails = mails;
  }

  record Inquiry(
      long id,
      @Schema(description = "공통 코드 inquiry_type") String typeCode,
      @Schema(description = "visitor·owner") String requesterType,
      @Schema(description = "연결된 가게") @Nullable InquiryPlace place,
      String body,
      @Nullable String linkUrl,
      @Schema(description = "가린 회신 이메일(s***@example.com). 지웠거나 없으면 null")
          @Nullable String replyEmail,
      @Schema(description = "개인정보 요청 종류") @Nullable String privacyKind,
      @Schema(description = "본인 확인 시각(개인정보 요청)") @Nullable Instant verifiedAt,
      @Schema(description = "new·in_progress·done·rejected") String status,
      @Nullable LocalDate dueOn,
      @Nullable String adminMemo,
      @Schema(description = "마지막으로 처리한 운영자의 공개 번호") @Nullable String handledBy,
      Instant createdAt,
      Instant updatedAt,
      @Schema(description = "고칠 때 If-Match로 보낼 값(ETag 헤더와 같음)") String etag) {}

  record InquiryPlace(String publicId, String name) {}

  record InquiryList(List<Inquiry> items, String nextPageToken) {}

  record InquiryPatch(
      @Schema(description = "new·in_progress·done·rejected") @Nullable String status,
      @Schema(description = "500자까지. null이면 지운다") @Nullable String adminMemo) {}

  record ReplyRequest(@Schema(description = "회신 본문") @NotBlank @Size(max = 2000) String body) {}

  record InquiryReasonRequest(
      @Schema(description = "사유(활동 기록에 남는다)") @NotBlank @Size(max = 200) String reason) {}

  record RevealedEmail(@Nullable String replyEmail) {}

  record InquiryExport(long inquiryId, Instant exportedAt, List<ExportedInquiry> inquiries) {}

  record ExportedInquiry(
      long id,
      String typeCode,
      String body,
      @Nullable String linkUrl,
      @Nullable String replyEmail,
      @Nullable String privacyKind,
      String status,
      Instant createdAt) {}

  record IntakeCreated(long intakeItemId) {}

  record Mail(
      long id,
      @Schema(description = "템플릿 코드") String template,
      @Schema(description = "가린 받는 주소") String toEmail,
      @Schema(description = "queued·sent·failed") String status,
      int attempts,
      Instant nextAttemptAt,
      @Nullable Instant sentAt,
      @Nullable String lastError,
      Instant createdAt) {}

  record MailList(List<Mail> items, String nextPageToken) {}

  @GetMapping(path = "/admin/inquiries", version = ApiVersions.V1)
  @RequiresPermission(Permission.INQUIRY_READ)
  ResponseEntity<InquiryList> listInquiries(
      @Parameter(description = "new·in_progress·done·rejected. 없으면 모두")
          @RequestParam(required = false)
          @Nullable String status,
      @Parameter(description = "공통 코드 inquiry_type") @RequestParam(required = false)
          @Nullable String typeCode,
      @Parameter(description = "true면 처리 기한을 넘긴 열린 문의만") @RequestParam(defaultValue = "false")
          boolean overdue,
      @RequestParam(required = false) @Nullable Integer pageSize,
      @RequestParam(required = false) @Nullable String pageToken) {
    if (status != null && !STATUSES.contains(status)) {
      throw new ApiException(
          ProblemCode.VALIDATION_FAILED, "status는 new·in_progress·done·rejected입니다.");
    }
    var page = inquiries.list(status, typeCode, overdue, pageSize, pageToken);
    return noStore()
        .body(
            new InquiryList(
                page.items().stream().map(AdminInquiriesController::inquiry).toList(),
                page.nextPageToken()));
  }

  @GetMapping(path = "/admin/inquiries/{id}", version = ApiVersions.V1)
  @RequiresPermission(Permission.INQUIRY_READ)
  ResponseEntity<Inquiry> getInquiry(@PathVariable long id) {
    InquiryRow row = inquiries.get(id);
    return noStore().eTag(InquiryAdminService.etag(row)).body(inquiry(row));
  }

  /** 상태·관리자 메모(JSON Merge Patch). 본인 확인 전 개인정보 요청을 완료로 바꾸면 422 {@code PRIVACY_NOT_VERIFIED}. */
  @PatchMapping(
      path = "/admin/inquiries/{id}",
      version = ApiVersions.V1,
      consumes = MergePatch.MEDIA_TYPE)
  @RequiresPermission(Permission.INQUIRY_HANDLE)
  ResponseEntity<Inquiry> updateInquiry(
      @PathVariable long id,
      @Parameter(in = ParameterIn.HEADER, description = "상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              content =
                  @Content(
                      mediaType = MergePatch.MEDIA_TYPE,
                      schema = @Schema(implementation = InquiryPatch.class)))
          @RequestBody
          JsonNode body,
      HttpServletRequest request) {
    MergePatch patch = MergePatch.of(body, PATCH_FIELDS);
    String status = patch.has("status") ? patch.requiredText("status", 20) : null;
    if (status != null && !STATUSES.contains(status)) {
      throw new ApiException(
          ProblemCode.VALIDATION_FAILED, "status는 new·in_progress·done·rejected입니다.");
    }
    InquiryRow row =
        inquiries.update(
            AdminActor.require(request),
            id,
            ifMatch,
            status,
            patch.has("adminMemo"),
            patch.text("adminMemo", 500));
    return noStore().eTag(InquiryAdminService.etag(row)).body(inquiry(row));
  }

  /** 회신 메일 보내기(발송함에 넣음). 회신 이메일이 없으면 422. */
  @PostMapping(path = "/admin/inquiries/{id}:reply", version = ApiVersions.V1)
  @RequiresPermission(Permission.INQUIRY_REPLY)
  ResponseEntity<Void> reply(
      @PathVariable long id, @Valid @RequestBody ReplyRequest body, HttpServletRequest request) {
    inquiries.reply(AdminActor.require(request), id, body.body().strip());
    return ResponseEntity.accepted().cacheControl(CacheControl.noStore()).build();
  }

  /** 회신 이메일 원문 보기. 사유가 활동 기록에 남는다. */
  @PostMapping(path = "/admin/inquiries/{id}:reveal-email", version = ApiVersions.V1)
  @RequiresPermission(Permission.PRIVACY_READ)
  ResponseEntity<RevealedEmail> revealEmail(
      @PathVariable long id,
      @Valid @RequestBody InquiryReasonRequest body,
      HttpServletRequest request) {
    return noStore()
        .body(
            new RevealedEmail(
                inquiries.revealEmail(AdminActor.require(request), id, body.reason().strip())));
  }

  /**
   * 개인정보 열람 요청의 내보내기: 그 이메일로 받은 문의 기록(JSON). 운영자가 받아 요청자에게 회신한다. 본인 확인 전이면 422 {@code
   * PRIVACY_NOT_VERIFIED}.
   */
  @PostMapping(path = "/admin/inquiries/{id}:export", version = ApiVersions.V1)
  @RequiresPermission(Permission.PRIVACY_EXPORT)
  ResponseEntity<InquiryExport> export(
      @PathVariable long id,
      @Valid @RequestBody InquiryReasonRequest body,
      HttpServletRequest request) {
    List<ExportedInquiry> records =
        inquiries.export(AdminActor.require(request), id, body.reason().strip()).stream()
            .map(row ->
                new ExportedInquiry(
                    row.id(),
                    row.typeCode(),
                    row.body(),
                    row.linkUrl(),
                    row.replyEmail(),
                    row.privacyKind(),
                    row.status(),
                    row.createdAt()))
            .toList();
    return noStore()
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            "attachment; filename=\"matfollow-privacy-" + id + ".json\"")
        .body(new InquiryExport(id, Instant.now(), records));
  }

  /** 영상 제보를 입력 대기열로 보낸다. 이미 대기 중이거나 등록된 영상이면 409. */
  @PostMapping(path = "/admin/inquiries/{id}:to-intake", version = ApiVersions.V1)
  @RequiresPermission(Permission.INTAKE_CREATE)
  ResponseEntity<IntakeCreated> toIntake(@PathVariable long id, HttpServletRequest request) {
    return noStore().body(new IntakeCreated(inquiries.toIntake(AdminActor.require(request), id)));
  }

  @GetMapping(path = "/admin/mail-outbox", version = ApiVersions.V1)
  @RequiresPermission(Permission.MAIL_READ)
  ResponseEntity<MailList> listMail(
      @Parameter(description = "queued·sent·failed. 없으면 모두") @RequestParam(required = false)
          @Nullable String status,
      @RequestParam(required = false) @Nullable Integer pageSize,
      @RequestParam(required = false) @Nullable String pageToken) {
    if (status != null && !MAIL_STATUSES.contains(status)) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "status는 queued·sent·failed입니다.");
    }
    var page = mails.list(status, pageSize, pageToken);
    return noStore()
        .body(
            new MailList(
                page.items().stream().map(AdminInquiriesController::mail).toList(),
                page.nextPageToken()));
  }

  /** 실패한 메일 다시 보내기. 실패 상태가 아니면 409. */
  @PostMapping(path = "/admin/mail-outbox/{id}:retry", version = ApiVersions.V1)
  @RequiresPermission(Permission.MAIL_RETRY)
  ResponseEntity<Mail> retryMail(@PathVariable long id, HttpServletRequest request) {
    return noStore().body(mail(mails.retry(AdminActor.require(request), id)));
  }

  private static ResponseEntity.BodyBuilder noStore() {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore());
  }

  private static Inquiry inquiry(InquiryRow row) {
    return new Inquiry(
        row.id(),
        row.typeCode(),
        row.requesterType(),
        row.placePublicId() == null || row.placeName() == null
            ? null
            : new InquiryPlace(row.placePublicId(), row.placeName()),
        row.body(),
        row.linkUrl(),
        InquiryAdminService.mask(row.replyEmail()),
        row.privacyKind(),
        row.verifiedAt(),
        row.status(),
        row.dueOn(),
        row.adminMemo(),
        row.handledByPublicId(),
        row.createdAt(),
        row.updatedAt(),
        InquiryAdminService.etag(row));
  }

  private static Mail mail(MailOutboxRow row) {
    return new Mail(
        row.id(),
        row.template(),
        String.valueOf(InquiryAdminService.mask(row.toEmail())),
        row.status(),
        row.attempts(),
        row.nextAttemptAt(),
        row.sentAt(),
        row.lastError(),
        row.createdAt());
  }
}
