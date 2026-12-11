package com.matfollow.content.web;

import com.matfollow.content.importing.ImportService;
import com.matfollow.content.importing.ImportService.ImportRun;
import com.matfollow.content.persistence.ImportRowResult;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.security.AdminActor;
import com.matfollow.shared.security.Permission;
import com.matfollow.shared.security.RequiresPermission;
import com.matfollow.shared.web.ApiVersions;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 일괄 등록 API(API 명세서 9.3, FR-ADMIN-13, 결정 기록 0030). 올리면 202로 답하고 화면은 진행 상태를 묻는다. */
@RestController
class AdminImportsController {

  private final ImportService imports;

  AdminImportsController(ImportService imports) {
    this.imports = imports;
  }

  record ImportRowView(
      @Schema(description = "스프레드시트 줄 번호(머리글이 1)") int rowNo,
      @Schema(description = "created(근거 초안 만듦)·skipped(이미 있음)·failed") String status,
      @Nullable String message,
      @Nullable String mediaPublicId,
      @Nullable Long visitId) {}

  record ImportRunView(
      long id,
      String fileName,
      @Schema(description = "running·done·failed") String status,
      int totalRows,
      @Schema(description = "처리한 행 수") int doneRows,
      int failedRows,
      @Schema(description = "올린 운영자의 공개 번호") String createdBy,
      Instant createdAt,
      @Nullable Instant finishedAt,
      List<ImportRowView> rows) {}

  /** CSV UTF-8 양식을 올린다(최대 1MB, 2,000행). 파일 모양이 틀리면 400이고 아무것도 만들지 않는다. */
  @PostMapping(
      path = "/admin/imports",
      version = ApiVersions.V1,
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @RequiresPermission(Permission.MEDIA_IMPORT)
  ResponseEntity<ImportRunView> upload(
      @RequestPart("file") MultipartFile file, HttpServletRequest request) {
    String name = file.getOriginalFilename();
    if (file.isEmpty() || name == null || name.isBlank()) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "파일을 골라 주세요.");
    }
    byte[] bytes;
    try {
      bytes = file.getBytes();
    } catch (IOException ex) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "파일을 읽지 못했습니다.");
    }
    String fileName = name.strip();
    ImportRun run =
        imports.start(
            AdminActor.require(request),
            fileName.length() > 200 ? fileName.substring(0, 200) : fileName,
            bytes);
    return ResponseEntity.accepted()
        .location(URI.create(request.getRequestURI() + "/" + run.run().id()))
        .cacheControl(CacheControl.noStore())
        .body(view(run));
  }

  @GetMapping(path = "/admin/imports/{id}", version = ApiVersions.V1)
  @RequiresPermission(Permission.MEDIA_IMPORT)
  ResponseEntity<ImportRunView> get(@PathVariable long id) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(view(imports.get(id)));
  }

  private static ImportRunView view(ImportRun run) {
    var r = run.run();
    return new ImportRunView(
        r.id(),
        r.fileName(),
        r.status(),
        r.totalRows(),
        r.doneRows(),
        r.failedRows(),
        r.createdByPublicId(),
        r.createdAt(),
        r.finishedAt(),
        run.rows().stream().map(AdminImportsController::row).toList());
  }

  private static ImportRowView row(ImportRowResult row) {
    return new ImportRowView(
        row.rowNo(), row.status(), row.message(), row.mediaPublicId(), row.visitId());
  }
}
