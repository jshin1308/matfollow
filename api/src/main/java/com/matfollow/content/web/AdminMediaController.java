package com.matfollow.content.web;

import com.matfollow.content.application.MediaAdminService;
import com.matfollow.content.application.MediaAdminService.MediaDetail;
import com.matfollow.content.application.MediaAdminService.MediaInput;
import com.matfollow.content.application.MediaAdminService.Menu;
import com.matfollow.content.application.MediaAdminService.PersonRole;
import com.matfollow.content.application.MediaAdminService.PublishChecklist;
import com.matfollow.content.application.MediaAdminService.VisitDetail;
import com.matfollow.content.persistence.MediaRow;
import com.matfollow.content.persistence.VisitRow;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.security.AdminActor;
import com.matfollow.shared.security.Permission;
import com.matfollow.shared.security.RequiresPermission;
import com.matfollow.shared.web.ApiVersions;
import com.matfollow.shared.web.Etags;
import com.matfollow.shared.web.MergePatch;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * 콘텐츠 입력 API(API 명세서 9.3, FR-ADMIN-06~14). 콘텐츠를 등록하고 가게를 연결해 근거 초안을 만든 뒤, 체크리스트를 거쳐 근거를 공개한다. 쓰기는
 * {@code If-Match}로 동시 수정을 막는다.
 */
@RestController
class AdminMediaController {

  private static final Set<String> MEDIA_STATUSES = Set.of("draft", "done", "skipped");

  private final MediaAdminService media;

  AdminMediaController(MediaAdminService media) {
    this.media = media;
  }

  record MediaSummary(
      String publicId,
      String url,
      @Nullable String title,
      long channelId,
      String channelName,
      @Nullable String programName,
      LocalDate publishedOn,
      boolean sponsored,
      @Schema(description = "draft(입력 중)·done(입력 끝)·skipped(제외)") String status,
      @Schema(description = "ok·private·removed·platform_ended") String linkStatus,
      @Schema(description = "정하지 않은 근거 수") int draftVisits,
      @Schema(description = "공개한 근거 수") int publishedVisits,
      String etag) {}

  record MediaList(List<MediaSummary> items, String nextPageToken, long totalSize) {}

  record Performer(String publicId, String name, @Schema(description = "host·guest") String role) {}

  record VisitMenu(
      String name, @Schema(description = "공통 코드 menu_size") @Nullable String sizeCode) {}

  record Visit(
      long id,
      String mediaPublicId,
      String placePublicId,
      String placeName,
      String placeAddress,
      @Schema(description = "영상에서 가게가 나오는 시각(초)") @Nullable Integer sceneSec,
      @Schema(description = "운영자가 쓴 한 줄 요약") @Nullable String summary,
      @Schema(description = "운영자 메모(공개 안 함)") @Nullable String note,
      @Schema(description = "draft·published·skipped·unlinked") String status,
      @Nullable String skipReason,
      @Nullable Instant publishedAt,
      List<VisitMenu> menus,
      String etag) {}

  record Media(
      String publicId,
      String platformCode,
      @Nullable String externalId,
      String url,
      @Nullable String title,
      long channelId,
      String channelName,
      @Nullable Long programId,
      @Nullable String programName,
      LocalDate publishedOn,
      boolean sponsored,
      @Nullable String sponsorNote,
      String linkStatus,
      String status,
      @Nullable String skipReason,
      @Nullable String skipNote,
      List<Performer> people,
      List<Visit> visits,
      Instant createdAt,
      String etag) {}

  /** 콘텐츠 등록 값. 제목·채널·게시일은 플레이어로 확인한 값(FR-ADMIN-07). */
  record CreateMediaRequest(
      @Schema(description = "영상 주소(유튜브 watch·youtu.be·shorts·live)") @NotBlank @Size(max = 500)
          String url,
      @Positive long channelId,
      @Positive @Nullable Long programId,
      @Size(max = 300) @Nullable String title,
      @NotNull LocalDate publishedOn,
      boolean sponsored,
      @Size(max = 200) @Nullable String sponsorNote) {}

  record MediaPatch(
      @Nullable Long channelId,
      @Nullable Long programId,
      @Schema(maxLength = 300) @Nullable String title,
      @Nullable LocalDate publishedOn,
      @Nullable Boolean sponsored,
      @Schema(maxLength = 200) @Nullable String sponsorNote) {}

  record PeopleRequest(@NotNull @Size(max = 30) List<@NotNull @Valid PerformerInput> people) {}

  record PerformerInput(
      @NotBlank @Size(max = 30) String personId,
      @NotBlank @Pattern(regexp = "host|guest") String role) {}

  record SkipRequest(
      @Schema(description = "공통 코드 skip_reason") @NotBlank @Size(max = 30) String reason,
      @Size(max = 300) @Nullable String note) {}

  record ReasonRequest(
      @Schema(description = "공통 코드 skip_reason") @NotBlank @Size(max = 30) String reason) {}

  record LinkPlaceRequest(
      @Schema(description = "가게 공개 번호") @NotBlank @Size(max = 30) String placeId) {}

  record VisitPatch(
      @Nullable Integer sceneSec,
      @Schema(maxLength = 200) @Nullable String summary,
      @Schema(maxLength = 300) @Nullable String note) {}

  record MenusRequest(@NotNull @Size(max = 30) List<@NotNull @Valid MenuInput> menus) {}

  record MenuInput(
      @NotBlank @Size(max = 100) String name, @Size(max = 10) @Nullable String sizeCode) {}

  /** 공개 체크리스트(FR-ADMIN-11, POL-CONT-11). 모두 true여야 공개한다. */
  record PublishRequest(
      @Schema(description = "가게를 특정했다(상호·위치가 영상과 맞음)") boolean placeIdentified,
      @Schema(description = "광고·협찬 표시를 확인했다") boolean sponsorshipChecked,
      @Schema(description = "국내 가게다") boolean domestic,
      @Schema(description = "가게·출연자와 이해관계가 없다") boolean noConflict,
      @Schema(description = "출연자 본인 채널이나 방송사 공식 채널의 원본 영상이다") boolean originalSourceChecked) {}

  // 콘텐츠

  @GetMapping(path = "/admin/media-items", version = ApiVersions.V1)
  @RequiresPermission(Permission.MEDIA_READ)
  ResponseEntity<MediaList> listMedia(
      @Parameter(description = "draft·done·skipped") @RequestParam(required = false)
          @Nullable String status,
      @RequestParam(required = false) @Nullable Long channelId,
      @Parameter(description = "제목") @RequestParam(required = false) @Nullable String q,
      @RequestParam(required = false) @Nullable Integer pageSize,
      @RequestParam(required = false) @Nullable String pageToken) {
    if (status != null && !MEDIA_STATUSES.contains(status)) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "status는 draft·done·skipped입니다.");
    }
    var page = media.list(status, channelId, q, pageSize, pageToken);
    return noStore()
        .body(
            new MediaList(
                page.items().stream().map(AdminMediaController::summary).toList(),
                page.nextPageToken(),
                page.totalSize()));
  }

  /** 콘텐츠 등록(FR-ADMIN-06·07). 같은 영상이 이미 있으면 409 {@code ALREADY_EXISTS}(설명에 공개 번호). */
  @PostMapping(path = "/admin/media-items", version = ApiVersions.V1)
  @RequiresPermission(Permission.MEDIA_EDIT)
  ResponseEntity<Media> createMedia(
      @Valid @RequestBody CreateMediaRequest body, HttpServletRequest request) {
    MediaDetail created =
        media.create(
            AdminActor.require(request),
            body.url().strip(),
            new MediaInput(
                body.channelId(),
                body.programId(),
                AdminCatalogController.blankToNull(body.title()),
                body.publishedOn(),
                body.sponsored(),
                AdminCatalogController.blankToNull(body.sponsorNote())));
    return ResponseEntity.created(
            URI.create(request.getRequestURI() + "/" + created.media().publicId()))
        .cacheControl(CacheControl.noStore())
        .eTag(created.etag())
        .body(media(created));
  }

  @GetMapping(path = "/admin/media-items/{publicId}", version = ApiVersions.V1)
  @RequiresPermission(Permission.MEDIA_READ)
  ResponseEntity<Media> getMedia(@PathVariable String publicId) {
    return withEtag(media.get(publicId));
  }

  /** 제목·채널·프로그램·게시일·광고 표시 고치기(JSON Merge Patch). */
  @PatchMapping(
      path = "/admin/media-items/{publicId}",
      version = ApiVersions.V1,
      consumes = MergePatch.MEDIA_TYPE)
  @RequiresPermission(Permission.MEDIA_EDIT)
  ResponseEntity<Media> updateMedia(
      @PathVariable String publicId,
      @Parameter(in = ParameterIn.HEADER, description = "상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              content =
                  @Content(
                      mediaType = MergePatch.MEDIA_TYPE,
                      schema = @Schema(implementation = MediaPatch.class)))
          @RequestBody
          JsonNode body,
      HttpServletRequest request) {
    MergePatch patch =
        MergePatch.of(
            body,
            Set.of("channelId", "programId", "title", "publishedOn", "sponsored", "sponsorNote"));
    MediaRow current = media.get(publicId).media();
    Long channelId = patch.has("channelId") ? patch.id("channelId") : (Long) current.channelId();
    if (channelId == null) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "channelId는 비울 수 없습니다.");
    }
    LocalDate publishedOn =
        patch.has("publishedOn") ? patch.date("publishedOn") : current.publishedOn();
    if (publishedOn == null) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "publishedOn은 비울 수 없습니다.");
    }
    var input =
        new MediaInput(
            channelId,
            patch.has("programId") ? patch.id("programId") : current.programId(),
            patch.has("title") ? patch.text("title", 300) : current.title(),
            publishedOn,
            patch.has("sponsored") ? patch.requiredBoolean("sponsored") : current.sponsored(),
            patch.has("sponsorNote") ? patch.text("sponsorNote", 200) : current.sponsorNote());
    return withEtag(media.update(AdminActor.require(request), publicId, ifMatch, input));
  }

  /** 콘텐츠 출연자를 통째로 바꾼다(고정 출연자 + 게스트, FR-ADMIN-08). */
  @PutMapping(path = "/admin/media-items/{publicId}/people", version = ApiVersions.V1)
  @RequiresPermission(Permission.MEDIA_EDIT)
  ResponseEntity<Media> replacePeople(
      @PathVariable String publicId,
      @Parameter(in = ParameterIn.HEADER, description = "상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      @Valid @RequestBody PeopleRequest body,
      HttpServletRequest request) {
    List<PersonRole> people =
        body.people().stream().map(p -> new PersonRole(p.personId().strip(), p.role())).toList();
    return withEtag(media.replacePeople(AdminActor.require(request), publicId, ifMatch, people));
  }

  /** 영상 전체 제외(해외, 이해관계 등, POL-CONT-02). 연결한 근거도 같은 사유로 제외한다. */
  @PostMapping(path = "/admin/media-items/{publicId}:skip", version = ApiVersions.V1)
  @RequiresPermission(Permission.MEDIA_PUBLISH)
  ResponseEntity<Media> skipMedia(
      @PathVariable String publicId,
      @Parameter(in = ParameterIn.HEADER, description = "상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      @Valid @RequestBody SkipRequest body,
      HttpServletRequest request) {
    return withEtag(
        media.skip(
            AdminActor.require(request),
            publicId,
            ifMatch,
            body.reason(),
            AdminCatalogController.blankToNull(body.note())));
  }

  /** 가게를 연결해 근거 초안을 만든다(FR-ADMIN-09). 콘텐츠의 ETag가 필요하다. */
  @PostMapping(path = "/admin/media-items/{publicId}/visits", version = ApiVersions.V1)
  @RequiresPermission(Permission.MEDIA_EDIT)
  ResponseEntity<Visit> linkPlace(
      @PathVariable String publicId,
      @Parameter(in = ParameterIn.HEADER, description = "콘텐츠 상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      @Valid @RequestBody LinkPlaceRequest body,
      HttpServletRequest request) {
    VisitDetail created =
        media.linkPlace(AdminActor.require(request), publicId, ifMatch, body.placeId().strip());
    return ResponseEntity.status(HttpStatus.CREATED)
        .location(
            URI.create(
                request
                    .getRequestURI()
                    .replaceFirst(
                        "/admin/media-items/.*$", "/admin/visits/" + created.visit().id())))
        .cacheControl(CacheControl.noStore())
        .eTag(created.etag())
        .body(visit(created));
  }

  // 근거

  /** 장면 시각·요약·메모 고치기(FR-ADMIN-10). 요약은 영상 내용을 옮겨 적지 않고 운영자가 쓴 한 줄이다. */
  @PatchMapping(
      path = "/admin/visits/{id}",
      version = ApiVersions.V1,
      consumes = MergePatch.MEDIA_TYPE)
  @RequiresPermission(Permission.MEDIA_EDIT)
  ResponseEntity<Visit> updateVisit(
      @PathVariable long id,
      @Parameter(in = ParameterIn.HEADER, description = "상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              content =
                  @Content(
                      mediaType = MergePatch.MEDIA_TYPE,
                      schema = @Schema(implementation = VisitPatch.class)))
          @RequestBody
          JsonNode body,
      HttpServletRequest request) {
    MergePatch patch = MergePatch.of(body, Set.of("sceneSec", "summary", "note"));
    VisitRow current = media.visit(id).visit();
    return withEtag(
        media.updateVisit(
            AdminActor.require(request),
            id,
            ifMatch,
            patch.has("sceneSec") ? patch.integer("sceneSec", 0, 86_400) : current.sceneSec(),
            patch.has("summary") ? patch.text("summary", 200) : current.summary(),
            patch.has("note") ? patch.text("note", 300) : current.note()));
  }

  @PutMapping(path = "/admin/visits/{id}/menus", version = ApiVersions.V1)
  @RequiresPermission(Permission.MEDIA_EDIT)
  ResponseEntity<Visit> replaceMenus(
      @PathVariable long id,
      @Parameter(in = ParameterIn.HEADER, description = "상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      @Valid @RequestBody MenusRequest body,
      HttpServletRequest request) {
    List<Menu> menus =
        body.menus().stream()
            .map(m ->
                new Menu(
                    AdminCatalogController.nfc(m.name()),
                    AdminCatalogController.blankToNull(m.sizeCode())))
            .toList();
    return withEtag(media.replaceMenus(AdminActor.require(request), id, ifMatch, menus));
  }

  /** 체크리스트를 거쳐 공개한다(FR-ADMIN-11). 하나라도 false면 422. */
  @PostMapping(path = "/admin/visits/{id}:publish", version = ApiVersions.V1)
  @RequiresPermission(Permission.MEDIA_PUBLISH)
  ResponseEntity<Visit> publishVisit(
      @PathVariable long id,
      @Parameter(in = ParameterIn.HEADER, description = "상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      @Valid @RequestBody PublishRequest body,
      HttpServletRequest request) {
    var checklist =
        new PublishChecklist(
            body.placeIdentified(),
            body.sponsorshipChecked(),
            body.domestic(),
            body.noConflict(),
            body.originalSourceChecked());
    return withEtag(media.publish(AdminActor.require(request), id, ifMatch, checklist));
  }

  /** 이 가게만 제외(특정 불가 등). */
  @PostMapping(path = "/admin/visits/{id}:skip", version = ApiVersions.V1)
  @RequiresPermission(Permission.MEDIA_PUBLISH)
  ResponseEntity<Visit> skipVisit(
      @PathVariable long id,
      @Parameter(in = ParameterIn.HEADER, description = "상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      @Valid @RequestBody ReasonRequest body,
      HttpServletRequest request) {
    return withEtag(media.skipVisit(AdminActor.require(request), id, ifMatch, body.reason()));
  }

  /** 연결 오류로 해제한다(지우지 않고 남김, FR-ADMIN-14). */
  @PostMapping(path = "/admin/visits/{id}:unlink", version = ApiVersions.V1)
  @RequiresPermission(Permission.MEDIA_PUBLISH)
  ResponseEntity<Visit> unlinkVisit(
      @PathVariable long id,
      @Parameter(in = ParameterIn.HEADER, description = "상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      @Valid @RequestBody ReasonRequest body,
      HttpServletRequest request) {
    return withEtag(media.unlink(AdminActor.require(request), id, ifMatch, body.reason()));
  }

  private static ResponseEntity.BodyBuilder noStore() {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore());
  }

  private static ResponseEntity<Media> withEtag(MediaDetail detail) {
    return noStore().eTag(detail.etag()).body(media(detail));
  }

  private static ResponseEntity<Visit> withEtag(VisitDetail detail) {
    return noStore().eTag(detail.etag()).body(visit(detail));
  }

  private static MediaSummary summary(MediaRow row) {
    return new MediaSummary(
        row.publicId(),
        row.url(),
        row.title(),
        row.channelId(),
        row.channelName(),
        row.programName(),
        row.publishedOn(),
        row.sponsored(),
        row.status(),
        row.linkStatus(),
        row.draftVisits(),
        row.publishedVisits(),
        Etags.of("media", row.id(), row.updatedAt()));
  }

  private static Media media(MediaDetail detail) {
    MediaRow m = detail.media();
    return new Media(
        m.publicId(),
        m.platformCode(),
        m.externalId(),
        m.url(),
        m.title(),
        m.channelId(),
        m.channelName(),
        m.programId(),
        m.programName(),
        m.publishedOn(),
        m.sponsored(),
        m.sponsorNote(),
        m.linkStatus(),
        m.status(),
        m.skipReason(),
        m.skipNote(),
        detail.people().stream().map(p -> new Performer(p.publicId(), p.name(), p.role())).toList(),
        detail.visits().stream().map(AdminMediaController::visit).toList(),
        m.createdAt(),
        detail.etag());
  }

  private static Visit visit(VisitDetail detail) {
    VisitRow v = detail.visit();
    return new Visit(
        v.id(),
        v.mediaPublicId(),
        v.placePublicId(),
        v.placeName(),
        v.placeAddress(),
        v.sceneSec(),
        v.summary(),
        v.note(),
        v.status(),
        v.skipReason(),
        v.publishedAt(),
        detail.menus().stream().map(m -> new VisitMenu(m.name(), m.sizeCode())).toList(),
        detail.etag());
  }
}
