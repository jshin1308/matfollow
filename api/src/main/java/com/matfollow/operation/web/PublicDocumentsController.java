package com.matfollow.operation.web;

import com.matfollow.operation.persistence.PublicDocumentMapper;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.web.ApiVersions;
import com.matfollow.shared.web.PublicCache;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.WebRequest;

/** 공개 약관·처리방침·공지와 화면 선택지(API 명세서 8.1). 읽기만 하므로 매퍼를 바로 쓴다. */
@RestController
class PublicDocumentsController {

  private static final Set<String> KINDS = Set.of("terms", "privacy", "notice");

  /** 공개해도 되는 공통 코드 묶음. 제외 사유·조치 사유 같은 운영 코드는 내보내지 않는다. */
  private static final Set<String> PUBLIC_CODE_GROUPS = Set.of("inquiry_type", "food_group");

  private static final String LANG = "ko";

  private final PublicDocumentMapper documents;
  private final PublicCache cache;

  PublicDocumentsController(PublicDocumentMapper documents, PublicCache cache) {
    this.documents = documents;
    this.cache = cache;
  }

  record SiteDocument(
      @Schema(description = "terms·privacy·notice") String kind,
      int version,
      @Schema(description = "본문(마크다운). 화면은 HTML로 바꿀 때 v-html 없이 안전하게 그린다") String body,
      Instant publishedAt,
      @Schema(description = "시행일") @Nullable LocalDate effectiveOn,
      @Schema(description = "게시한 판 번호(최근 판부터). 이전 판 보기에 쓴다") List<Integer> versions) {}

  @GetMapping(path = "/site-documents/{kind}", version = ApiVersions.V1)
  ResponseEntity<SiteDocument> document(
      @PathVariable String kind,
      @Parameter(description = "판 번호. 없으면 최근 판") @RequestParam(required = false)
          @Nullable Integer version,
      WebRequest request) {
    if (!KINDS.contains(kind)) {
      throw notFound();
    }
    var row = documents.findPublished(kind, LANG, version);
    if (row == null) {
      throw notFound();
    }
    return cache.respond(
        new SiteDocument(
            row.kind(),
            row.version(),
            row.body(),
            row.publishedAt(),
            row.effectiveOn(),
            documents.findPublishedVersions(kind, LANG)),
        request);
  }

  record Code(String code, @Nullable String parentCode, String label) {}

  record CommonCodes(String group, List<Code> items) {}

  /** 화면 선택지(문의 유형, 음식 종류). 활성 코드와 한국어 이름. */
  @GetMapping(path = "/common-codes/{group}", version = ApiVersions.V1)
  ResponseEntity<CommonCodes> codes(@PathVariable String group, WebRequest request) {
    if (!PUBLIC_CODE_GROUPS.contains(group)) {
      throw notFound();
    }
    return cache.respond(
        new CommonCodes(
            group,
            documents.findActiveCodes(group, LANG).stream()
                .map(c -> new Code(c.code(), c.parentCode(), c.label()))
                .toList()),
        request);
  }

  private static ApiException notFound() {
    return new ApiException(ProblemCode.NOT_FOUND, "찾을 수 없습니다.");
  }
}
