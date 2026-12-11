package com.matfollow.place.web;

import com.matfollow.place.application.PlaceAdminService;
import com.matfollow.place.application.PlaceAdminService.ManualPlace;
import com.matfollow.place.application.PlaceAdminService.PlaceChange;
import com.matfollow.place.application.PlaceAdminService.PlaceDetail;
import com.matfollow.place.persistence.LicensePlaceRow;
import com.matfollow.place.persistence.PlaceHourRow;
import com.matfollow.place.persistence.PlaceLinkRow;
import com.matfollow.place.persistence.PlaceListRow;
import com.matfollow.place.persistence.PlaceNameRow;
import com.matfollow.place.persistence.PlaceRow;
import com.matfollow.place.persistence.PlaceStatusEventRow;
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
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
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

/** 관리자 가게 관리 API(API 명세서 9.4, FR-ADMIN-09·15·19). 쓰기는 {@code If-Match}로 동시 수정을 막는다(5장). */
@RestController
class AdminPlacesController {

  private static final Set<String> PATCH_FIELDS =
      Set.of(
          "name",
          "address",
          "location",
          "adminArea",
          "locality",
          "sigunguCode",
          "foodGroup",
          "ownerChangedOn",
          "verified");

  private final PlaceAdminService places;

  AdminPlacesController(PlaceAdminService places) {
    this.places = places;
  }

  /** 좌표(WGS84). */
  record Location(
      @DecimalMin("-180") @DecimalMax("180") double longitude,
      @DecimalMin("-90") @DecimalMax("90") double latitude) {}

  /** 가게 목록 한 줄. */
  record PlaceSummary(
      String publicId,
      String name,
      String address,
      @Schema(description = "open·closed·unknown") String status,
      @Schema(description = "license(인허가)·manual(직접 등록)") String source,
      @Nullable Instant verifiedAt,
      @Nullable Instant deletedAt,
      @Schema(description = "공개 근거 수") int publishedVisits,
      String etag) {}

  record PlaceList(List<PlaceSummary> items, String nextPageToken, long totalSize) {}

  record Hour(
      @Schema(description = "ISO 8601 요일: 1=월 ~ 7=일") @Min(1) @Max(7) int weekday,
      @Schema(type = "string", example = "11:30") @Nullable LocalTime opensAt,
      @Schema(type = "string", example = "21:00") @Nullable LocalTime closesAt,
      @Schema(description = "자정을 넘겨 닫음") boolean closesNextDay,
      boolean dayOff,
      @Size(max = 200) @Nullable String memo) {}

  record Link(
      @Schema(
              description = "map·booking·delivery·official·sns(서비스로 정해짐)",
              accessMode = Schema.AccessMode.READ_ONLY)
          @Nullable String kind,
      @NotBlank String service,
      @Size(max = 60) @Nullable String externalId,
      @NotBlank @Size(max = 500) String url) {}

  record Name(
      @NotBlank @Size(max = 100) String name,
      @NotBlank @Pattern(regexp = "alias|translation") String kind,
      @Size(max = 10) @Nullable String lang) {}

  record StatusEvent(
      long id,
      String status,
      @Schema(description = "license·submission·admin") String source,
      LocalDate observedOn,
      @Nullable String evidence,
      @Schema(description = "확인한 운영자의 공개 번호") @Nullable String createdBy,
      Instant createdAt) {}

  /** 가게 상세(관리자). */
  record Place(
      String publicId,
      String slug,
      String source,
      @Nullable String licenseMgmtNo,
      String name,
      String countryCode,
      @Nullable String adminArea,
      @Nullable String locality,
      @Nullable String sigunguCode,
      String address,
      @Nullable Location location,
      @Nullable String coordSource,
      String timezone,
      @Nullable String businessType,
      @Nullable String foodGroup,
      String status,
      @Nullable LocalDate closedOn,
      @Nullable Instant verifiedAt,
      @Nullable LocalDate ownerChangedOn,
      @Nullable Instant deletedAt,
      List<Hour> hours,
      List<Link> links,
      List<Name> names,
      List<StatusEvent> statusEvents,
      String etag) {}

  /** 인허가 식당. {@code linkedPlace}가 있으면 이미 우리 가게로 등록돼 있다. */
  record LicensePlace(
      String mgmtNo,
      @Schema(description = "general_restaurant·rest_restaurant·bakery") String serviceCode,
      String name,
      @Nullable String roadAddress,
      @Nullable String jibunAddress,
      @Nullable String categoryName,
      boolean open,
      @Nullable String statusName,
      @Nullable LocalDate closedOn,
      @Nullable Location location,
      @Nullable String linkedPlace) {}

  record LicensePlaceList(List<LicensePlace> items, String nextPageToken) {}

  /** 직접 등록 값. */
  record ManualPlaceRequest(
      @NotBlank @Size(max = 100) String name,
      @NotBlank @Size(max = 300) String address,
      @NotNull @Valid Location location,
      @Size(max = 50) @Nullable String adminArea,
      @Size(max = 50) @Nullable String locality,
      @Pattern(regexp = "^[0-9]{5}$") @Nullable String sigunguCode,
      @Schema(description = "같은 이름의 인허가 식당이 근처에 있어도 다른 가게임을 확인했으면 true")
          boolean confirmedNotInLicense) {}

  /** 가게 등록: 인허가 관리번호 또는 직접 등록 값 중 하나. */
  record CreatePlaceRequest(
      @Size(min = 1, max = 40) @Nullable String licenseMgmtNo,
      @Valid @Nullable ManualPlaceRequest manual) {}

  record HoursRequest(@NotNull @Size(max = 50) List<@NotNull @Valid Hour> hours) {}

  record LinksRequest(@NotNull @Size(max = 20) List<@NotNull @Valid Link> links) {}

  record NamesRequest(@NotNull @Size(max = 30) List<@NotNull @Valid Name> names) {}

  record StatusEventRequest(
      @NotBlank @Pattern(regexp = "open|closed|unknown") String status,
      @NotNull @PastOrPresent LocalDate observedOn,
      @Schema(description = "근거: 인허가 변경일, 공식 SNS 주소, 문의 번호 등") @Size(max = 300)
          @Nullable String evidence) {}

  @GetMapping(path = "/admin/places", version = ApiVersions.V1)
  @RequiresPermission(Permission.PLACE_READ)
  ResponseEntity<PlaceList> listPlaces(
      @Parameter(description = "상호·별칭·초성") @RequestParam(required = false) @Nullable String q,
      @Parameter(description = "open·closed·unknown") @RequestParam(required = false)
          @Nullable String status,
      @Parameter(description = "true면 휴지통(삭제 표시한 가게)") @RequestParam(defaultValue = "false")
          boolean deleted,
      @RequestParam(required = false) @Nullable Integer pageSize,
      @RequestParam(required = false) @Nullable String pageToken) {
    if (status != null && !Set.of("open", "closed", "unknown").contains(status)) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "status는 open·closed·unknown입니다.");
    }
    var page = places.list(q, status, deleted, pageSize, pageToken);
    return noStore()
        .body(
            new PlaceList(
                page.items().stream().map(AdminPlacesController::summary).toList(),
                page.nextPageToken(),
                page.totalSize()));
  }

  /** 가게 등록(FR-ADMIN-09). 인허가 식당이면 {@code licenseMgmtNo}, 아니면 {@code manual}. */
  @PostMapping(path = "/admin/places", version = ApiVersions.V1)
  @RequiresPermission(Permission.PLACE_EDIT)
  ResponseEntity<Place> createPlace(
      @Valid @RequestBody CreatePlaceRequest body, HttpServletRequest request) {
    if ((body.licenseMgmtNo() == null) == (body.manual() == null)) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "licenseMgmtNo와 manual 중 하나만 보내세요.");
    }
    AdminActor actor = AdminActor.require(request);
    PlaceDetail created;
    if (body.licenseMgmtNo() != null) {
      created = places.createFromLicense(actor, body.licenseMgmtNo());
    } else {
      ManualPlaceRequest manual = body.manual();
      created =
          places.createManual(
              actor,
              new ManualPlace(
                  manual.name().strip(),
                  manual.address().strip(),
                  manual.location().longitude(),
                  manual.location().latitude(),
                  manual.adminArea(),
                  manual.locality(),
                  manual.sigunguCode(),
                  manual.confirmedNotInLicense()));
    }
    return ResponseEntity.created(
            URI.create(request.getRequestURI() + "/" + created.place().publicId()))
        .cacheControl(CacheControl.noStore())
        .eTag(created.etag())
        .body(place(created));
  }

  @GetMapping(path = "/admin/places/{publicId}", version = ApiVersions.V1)
  @RequiresPermission(Permission.PLACE_READ)
  ResponseEntity<Place> getPlace(@PathVariable String publicId) {
    return withEtag(places.get(publicId));
  }

  /** 기본 정보 고치기(JSON Merge Patch). {@code verified: true}면 마지막 확인일을 지금으로 바꾼다. */
  @PatchMapping(
      path = "/admin/places/{publicId}",
      version = ApiVersions.V1,
      consumes = MergePatch.MEDIA_TYPE)
  @RequiresPermission(Permission.PLACE_EDIT)
  ResponseEntity<Place> updatePlace(
      @PathVariable String publicId,
      @Parameter(in = ParameterIn.HEADER, description = "상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              content =
                  @Content(
                      mediaType = MergePatch.MEDIA_TYPE,
                      schema = @Schema(implementation = PlacePatch.class)))
          @RequestBody
          JsonNode body,
      HttpServletRequest request) {
    MergePatch patch = MergePatch.of(body, PATCH_FIELDS);
    Double longitude = null;
    Double latitude = null;
    if (patch.has("location")) {
      JsonNode location = body.get("location");
      if (location == null || !location.isObject()) {
        throw new ApiException(ProblemCode.VALIDATION_FAILED, "location은 지울 수 없습니다.");
      }
      MergePatch point = MergePatch.of(location, Set.of("longitude", "latitude"));
      longitude = point.requiredNumber("longitude", -180, 180);
      latitude = point.requiredNumber("latitude", -90, 90);
    }
    String sigungu = patch.text("sigunguCode", 5);
    if (sigungu != null && !sigungu.matches("^[0-9]{5}$")) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "sigunguCode는 숫자 5자리입니다.");
    }
    var change =
        new PlaceChange(
            patch.has("name") ? patch.requiredText("name", 100) : null,
            patch.has("address") ? patch.requiredText("address", 300) : null,
            longitude,
            latitude,
            patch.has("adminArea"),
            patch.text("adminArea", 50),
            patch.has("locality"),
            patch.text("locality", 50),
            patch.has("sigunguCode"),
            sigungu,
            patch.has("foodGroup"),
            patch.text("foodGroup", 30),
            patch.has("ownerChangedOn"),
            patch.date("ownerChangedOn"),
            patch.has("verified") && patch.requiredBoolean("verified"));
    return withEtag(places.update(AdminActor.require(request), publicId, ifMatch, change));
  }

  /** OpenAPI 문서용 Merge Patch 모양. 빠진 필드는 그대로, null은 지운다(name·address·location은 지울 수 없음). */
  record PlacePatch(
      @Schema(maxLength = 100) @Nullable String name,
      @Schema(maxLength = 300) @Nullable String address,
      @Nullable Location location,
      @Schema(maxLength = 50) @Nullable String adminArea,
      @Schema(maxLength = 50) @Nullable String locality,
      @Schema(pattern = "^[0-9]{5}$") @Nullable String sigunguCode,
      @Schema(description = "공통 코드 food_group") @Nullable String foodGroup,
      @Nullable LocalDate ownerChangedOn,
      @Schema(description = "true면 마지막 확인일을 지금으로") @Nullable Boolean verified) {}

  @PutMapping(path = "/admin/places/{publicId}/hours", version = ApiVersions.V1)
  @RequiresPermission(Permission.PLACE_EDIT)
  ResponseEntity<Place> replaceHours(
      @PathVariable String publicId,
      @Parameter(in = ParameterIn.HEADER, description = "상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      @Valid @RequestBody HoursRequest body,
      HttpServletRequest request) {
    List<PlaceHourRow> hours =
        body.hours().stream()
            .map(h ->
                new PlaceHourRow(
                    h.weekday(),
                    h.opensAt(),
                    h.closesAt(),
                    h.closesNextDay(),
                    h.dayOff(),
                    blankToNull(h.memo())))
            .toList();
    return withEtag(places.replaceHours(AdminActor.require(request), publicId, ifMatch, hours));
  }

  @PutMapping(path = "/admin/places/{publicId}/links", version = ApiVersions.V1)
  @RequiresPermission(Permission.PLACE_EDIT)
  ResponseEntity<Place> replaceLinks(
      @PathVariable String publicId,
      @Parameter(in = ParameterIn.HEADER, description = "상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      @Valid @RequestBody LinksRequest body,
      HttpServletRequest request) {
    List<PlaceLinkRow> links =
        body.links().stream()
            .map(l ->
                new PlaceLinkRow("", l.service(), blankToNull(l.externalId()), l.url().strip()))
            .toList();
    return withEtag(places.replaceLinks(AdminActor.require(request), publicId, ifMatch, links));
  }

  @PutMapping(path = "/admin/places/{publicId}/names", version = ApiVersions.V1)
  @RequiresPermission(Permission.PLACE_EDIT)
  ResponseEntity<Place> replaceNames(
      @PathVariable String publicId,
      @Parameter(in = ParameterIn.HEADER, description = "상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      @Valid @RequestBody NamesRequest body,
      HttpServletRequest request) {
    List<PlaceNameRow> names =
        body.names().stream()
            .map(n ->
                new PlaceNameRow(
                    java.text.Normalizer.normalize(n.name().strip(), java.text.Normalizer.Form.NFC),
                    n.kind(),
                    blankToNull(n.lang())))
            .toList();
    return withEtag(places.replaceNames(AdminActor.require(request), publicId, ifMatch, names));
  }

  /** 삭제 표시(휴지통으로). */
  @DeleteMapping(path = "/admin/places/{publicId}", version = ApiVersions.V1)
  @RequiresPermission(Permission.PLACE_DELETE)
  ResponseEntity<Void> deletePlace(
      @PathVariable String publicId,
      @Parameter(in = ParameterIn.HEADER, description = "상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      HttpServletRequest request) {
    places.delete(AdminActor.require(request), publicId, ifMatch);
    return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
  }

  /** 영업 상태 확인 기록(FR-ADMIN-19). 쌓기만 하는 이력이라 {@code If-Match}를 받지 않는다. */
  @PostMapping(path = "/admin/places/{publicId}/status-events", version = ApiVersions.V1)
  @RequiresPermission(Permission.PLACE_EDIT)
  ResponseEntity<Place> recordStatus(
      @PathVariable String publicId,
      @Valid @RequestBody StatusEventRequest body,
      HttpServletRequest request) {
    PlaceDetail detail =
        places.recordStatus(
            AdminActor.require(request),
            publicId,
            body.status(),
            body.observedOn(),
            blankToNull(body.evidence()));
    return ResponseEntity.status(HttpStatus.CREATED)
        .cacheControl(CacheControl.noStore())
        .eTag(detail.etag())
        .body(place(detail));
  }

  /** 인허가 식당 검색(근거 등록 4단계에서 우리 가게와 함께 찾는다, FR-ADMIN-09). */
  @GetMapping(path = "/admin/license-places", version = ApiVersions.V1)
  @RequiresPermission(Permission.PLACE_READ)
  ResponseEntity<LicensePlaceList> searchLicensePlaces(
      @Parameter(description = "상호(1~50자)", required = true) @RequestParam String q,
      @Parameter(description = "true면 영업 중만") @RequestParam(required = false)
          @Nullable Boolean open,
      @RequestParam(required = false) @Nullable Integer pageSize) {
    if (q.isBlank() || q.length() > 50) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "q는 1~50자입니다.");
    }
    int limit = com.matfollow.shared.web.PageTokens.pageSize(pageSize);
    List<LicensePlace> items =
        places.searchLicense(q, open, limit).stream().map(AdminPlacesController::license).toList();
    return noStore().body(new LicensePlaceList(items, ""));
  }

  private static ResponseEntity.BodyBuilder noStore() {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore());
  }

  private static ResponseEntity<Place> withEtag(PlaceDetail detail) {
    return noStore().eTag(detail.etag()).body(place(detail));
  }

  private static PlaceSummary summary(PlaceListRow row) {
    return new PlaceSummary(
        row.publicId(),
        row.name(),
        row.address(),
        row.status(),
        row.source(),
        row.verifiedAt(),
        row.deletedAt(),
        row.publishedVisits(),
        Etags.of(row.id(), row.updatedAt()));
  }

  private static Place place(PlaceDetail detail) {
    PlaceRow p = detail.place();
    return new Place(
        p.publicId(),
        p.slug(),
        p.source(),
        p.licenseMgmtNo(),
        p.name(),
        p.countryCode(),
        p.adminArea(),
        p.locality(),
        p.sigunguCode(),
        p.address(),
        location(p.longitude(), p.latitude()),
        p.coordSource(),
        p.timezone(),
        p.businessType(),
        p.foodGroup(),
        p.status(),
        p.closedOn(),
        p.verifiedAt(),
        p.ownerChangedOn(),
        p.deletedAt(),
        detail.hours().stream()
            .map(h ->
                new Hour(
                    h.weekday(),
                    h.opensAt(),
                    h.closesAt(),
                    h.closesNextDay(),
                    h.dayOff(),
                    h.memo()))
            .toList(),
        detail.links().stream()
            .map(l -> new Link(l.kind(), l.service(), l.externalId(), l.url()))
            .toList(),
        detail.names().stream().map(n -> new Name(n.name(), n.kind(), n.lang())).toList(),
        detail.statusEvents().stream().map(AdminPlacesController::statusEvent).toList(),
        detail.etag());
  }

  private static StatusEvent statusEvent(PlaceStatusEventRow e) {
    return new StatusEvent(
        e.id(),
        e.status(),
        e.source(),
        e.observedOn(),
        e.evidence(),
        e.createdByPublicId(),
        e.createdAt());
  }

  private static LicensePlace license(LicensePlaceRow l) {
    return new LicensePlace(
        l.mgmtNo(),
        l.serviceCode(),
        l.name(),
        l.roadAddress(),
        l.jibunAddress(),
        l.categoryName(),
        l.open(),
        l.statusName(),
        l.closedOn(),
        location(l.longitude(), l.latitude()),
        l.linkedPlacePublicId());
  }

  private static @Nullable Location location(
      @Nullable Double longitude, @Nullable Double latitude) {
    return longitude == null || latitude == null ? null : new Location(longitude, latitude);
  }

  private static @Nullable String blankToNull(@Nullable String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }
}
