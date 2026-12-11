package com.matfollow.content.web;

import com.matfollow.content.application.CatalogAdminService;
import com.matfollow.content.application.CatalogAdminService.ChannelInput;
import com.matfollow.content.application.CatalogAdminService.ProgramDetail;
import com.matfollow.content.persistence.ChannelRow;
import com.matfollow.content.persistence.PersonRefRow;
import com.matfollow.content.persistence.PersonRow;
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
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.text.Normalizer;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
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

/** 출연자·채널·프로그램 관리 API(API 명세서 9.3, FR-ADMIN-16). 쓰기는 {@code If-Match}로 동시 수정을 막는다. */
@RestController
class AdminCatalogController {

  /** 유튜브 채널 ID(UC로 시작하는 24자). */
  static final String CHANNEL_ID_PATTERN = "^UC[A-Za-z0-9_-]{22}$";

  /** 유튜브 핸들(@ 없이 3~30자). 한글 핸들도 있어 공백·{@code @}·{@code /}만 막는다. */
  static final String HANDLE_PATTERN = "^[^\\s@/]{3,30}$";

  private final CatalogAdminService catalog;

  AdminCatalogController(CatalogAdminService catalog) {
    this.catalog = catalog;
  }

  // 출연자

  record Person(
      String publicId,
      String slug,
      String name,
      @Schema(description = "공개 근거가 있는 가게 수") int publishedPlaces,
      @Nullable Instant deletedAt,
      String etag) {}

  record PersonList(List<Person> items, String nextPageToken) {}

  record PersonRequest(@NotBlank @Size(max = 50) String name) {}

  record PersonPatch(@Schema(maxLength = 50) @Nullable String name) {}

  @GetMapping(path = "/admin/people", version = ApiVersions.V1)
  @RequiresPermission(Permission.PERSON_READ)
  ResponseEntity<PersonList> listPeople(
      @Parameter(description = "이름") @RequestParam(required = false) @Nullable String q,
      @Parameter(description = "true면 휴지통") @RequestParam(defaultValue = "false") boolean deleted,
      @RequestParam(required = false) @Nullable Integer pageSize,
      @RequestParam(required = false) @Nullable String pageToken) {
    var page = catalog.people(q, deleted, pageSize, pageToken);
    return noStore()
        .body(
            new PersonList(
                page.items().stream().map(AdminCatalogController::person).toList(),
                page.nextPageToken()));
  }

  @PostMapping(path = "/admin/people", version = ApiVersions.V1)
  @RequiresPermission(Permission.PERSON_EDIT)
  ResponseEntity<Person> createPerson(
      @Valid @RequestBody PersonRequest body, HttpServletRequest request) {
    PersonRow row = catalog.createPerson(AdminActor.require(request), nfc(body.name()));
    return ResponseEntity.created(URI.create(request.getRequestURI() + "/" + row.publicId()))
        .cacheControl(CacheControl.noStore())
        .eTag(CatalogAdminService.etag(row))
        .body(person(row));
  }

  @GetMapping(path = "/admin/people/{publicId}", version = ApiVersions.V1)
  @RequiresPermission(Permission.PERSON_READ)
  ResponseEntity<Person> getPerson(@PathVariable String publicId) {
    PersonRow row = catalog.person(publicId);
    return noStore().eTag(CatalogAdminService.etag(row)).body(person(row));
  }

  @PatchMapping(
      path = "/admin/people/{publicId}",
      version = ApiVersions.V1,
      consumes = MergePatch.MEDIA_TYPE)
  @RequiresPermission(Permission.PERSON_EDIT)
  ResponseEntity<Person> updatePerson(
      @PathVariable String publicId,
      @Parameter(in = ParameterIn.HEADER, description = "상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              content =
                  @Content(
                      mediaType = MergePatch.MEDIA_TYPE,
                      schema = @Schema(implementation = PersonPatch.class)))
          @RequestBody
          JsonNode body,
      HttpServletRequest request) {
    MergePatch patch = MergePatch.of(body, Set.of("name"));
    AdminActor actor = AdminActor.require(request);
    PersonRow row =
        patch.has("name")
            ? catalog.renamePerson(actor, publicId, ifMatch, patch.requiredText("name", 50))
            : catalog.renamePerson(actor, publicId, ifMatch, catalog.person(publicId).name());
    return noStore().eTag(CatalogAdminService.etag(row)).body(person(row));
  }

  @DeleteMapping(path = "/admin/people/{publicId}", version = ApiVersions.V1)
  @RequiresPermission(Permission.PERSON_EDIT)
  ResponseEntity<Void> deletePerson(
      @PathVariable String publicId,
      @Parameter(in = ParameterIn.HEADER, description = "상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      HttpServletRequest request) {
    catalog.deletePerson(AdminActor.require(request), publicId, ifMatch);
    return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
  }

  // 채널

  record Channel(
      long id,
      String platformCode,
      @Schema(description = "유튜브 채널 ID(UC…)") @Nullable String externalId,
      @Schema(description = "핸들(@ 없이)") @Nullable String handle,
      String name,
      @Nullable PersonRef owner,
      @Nullable Instant deletedAt,
      String etag) {}

  record PersonRef(String publicId, String name) {}

  record ChannelList(List<Channel> items, String nextPageToken) {}

  record ChannelRequest(
      @Pattern(regexp = CHANNEL_ID_PATTERN) @Nullable String externalId,
      @Pattern(regexp = HANDLE_PATTERN) @Nullable String handle,
      @NotBlank @Size(max = 100) String name,
      @Schema(description = "대표 출연자 공개 번호(본인 채널이면)") @Size(max = 30)
          @Nullable String ownerPersonId) {}

  record ChannelPatch(
      @Schema(pattern = CHANNEL_ID_PATTERN) @Nullable String externalId,
      @Schema(pattern = HANDLE_PATTERN) @Nullable String handle,
      @Schema(maxLength = 100) @Nullable String name,
      @Nullable String ownerPersonId) {}

  @GetMapping(path = "/admin/channels", version = ApiVersions.V1)
  @RequiresPermission(Permission.PERSON_READ)
  ResponseEntity<ChannelList> listChannels(
      @Parameter(description = "이름·핸들") @RequestParam(required = false) @Nullable String q,
      @RequestParam(required = false) @Nullable Integer pageSize,
      @RequestParam(required = false) @Nullable String pageToken) {
    var page = catalog.channels(q, pageSize, pageToken);
    return noStore()
        .body(
            new ChannelList(
                page.items().stream().map(AdminCatalogController::channel).toList(),
                page.nextPageToken()));
  }

  @PostMapping(path = "/admin/channels", version = ApiVersions.V1)
  @RequiresPermission(Permission.PERSON_EDIT)
  ResponseEntity<Channel> createChannel(
      @Valid @RequestBody ChannelRequest body, HttpServletRequest request) {
    ChannelRow row =
        catalog.createChannel(
            AdminActor.require(request),
            new ChannelInput(
                blankToNull(body.externalId()),
                blankToNull(body.handle()),
                nfc(body.name()),
                blankToNull(body.ownerPersonId())));
    return ResponseEntity.created(URI.create(request.getRequestURI() + "/" + row.id()))
        .cacheControl(CacheControl.noStore())
        .eTag(CatalogAdminService.etag(row))
        .body(channel(row));
  }

  @GetMapping(path = "/admin/channels/{id}", version = ApiVersions.V1)
  @RequiresPermission(Permission.PERSON_READ)
  ResponseEntity<Channel> getChannel(@PathVariable long id) {
    ChannelRow row = catalog.channel(id);
    return noStore().eTag(CatalogAdminService.etag(row)).body(channel(row));
  }

  @PatchMapping(
      path = "/admin/channels/{id}",
      version = ApiVersions.V1,
      consumes = MergePatch.MEDIA_TYPE)
  @RequiresPermission(Permission.PERSON_EDIT)
  ResponseEntity<Channel> updateChannel(
      @PathVariable long id,
      @Parameter(in = ParameterIn.HEADER, description = "상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              content =
                  @Content(
                      mediaType = MergePatch.MEDIA_TYPE,
                      schema = @Schema(implementation = ChannelPatch.class)))
          @RequestBody
          JsonNode body,
      HttpServletRequest request) {
    MergePatch patch = MergePatch.of(body, Set.of("externalId", "handle", "name", "ownerPersonId"));
    ChannelRow current = catalog.channel(id);
    String externalId =
        patch.has("externalId")
            ? matching(patch.text("externalId", 24), CHANNEL_ID_PATTERN, "externalId")
            : current.externalId();
    String handle =
        patch.has("handle")
            ? matching(patch.text("handle", 30), HANDLE_PATTERN, "handle")
            : current.handle();
    ChannelRow row =
        catalog.updateChannel(
            AdminActor.require(request),
            id,
            ifMatch,
            new ChannelInput(
                externalId,
                handle,
                patch.has("name") ? patch.requiredText("name", 100) : current.name(),
                patch.has("ownerPersonId")
                    ? patch.text("ownerPersonId", 30)
                    : current.ownerPersonPublicId()));
    return noStore().eTag(CatalogAdminService.etag(row)).body(channel(row));
  }

  @DeleteMapping(path = "/admin/channels/{id}", version = ApiVersions.V1)
  @RequiresPermission(Permission.PERSON_EDIT)
  ResponseEntity<Void> deleteChannel(
      @PathVariable long id,
      @Parameter(in = ParameterIn.HEADER, description = "상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      HttpServletRequest request) {
    catalog.deleteChannel(AdminActor.require(request), id, ifMatch);
    return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
  }

  // 프로그램

  record Program(
      long id,
      long channelId,
      String channelName,
      String name,
      @Schema(description = "고정 출연자. 콘텐츠 출연자의 기본값") List<PersonRef> hosts,
      @Nullable Instant deletedAt,
      String etag) {}

  record ProgramList(List<Program> items) {}

  record ProgramRequest(@Positive long channelId, @NotBlank @Size(max = 100) String name) {}

  record ProgramPatch(@Schema(maxLength = 100) @Nullable String name) {}

  record HostsRequest(@NotNull @Size(max = 20) List<@NotBlank @Size(max = 30) String> personIds) {}

  /** 프로그램은 채널마다 몇 개뿐이라 쪽을 나누지 않는다. */
  @GetMapping(path = "/admin/programs", version = ApiVersions.V1)
  @RequiresPermission(Permission.PERSON_READ)
  ResponseEntity<ProgramList> listPrograms(
      @Parameter(description = "이 채널의 프로그램만") @RequestParam(required = false)
          @Nullable Long channelId) {
    return noStore()
        .body(
            new ProgramList(
                catalog.programs(channelId).stream()
                    .map(AdminCatalogController::program)
                    .toList()));
  }

  @PostMapping(path = "/admin/programs", version = ApiVersions.V1)
  @RequiresPermission(Permission.PERSON_EDIT)
  ResponseEntity<Program> createProgram(
      @Valid @RequestBody ProgramRequest body, HttpServletRequest request) {
    ProgramDetail detail =
        catalog.createProgram(AdminActor.require(request), body.channelId(), nfc(body.name()));
    return ResponseEntity.created(URI.create(request.getRequestURI() + "/" + detail.program().id()))
        .cacheControl(CacheControl.noStore())
        .eTag(detail.etag())
        .body(program(detail));
  }

  @GetMapping(path = "/admin/programs/{id}", version = ApiVersions.V1)
  @RequiresPermission(Permission.PERSON_READ)
  ResponseEntity<Program> getProgram(@PathVariable long id) {
    return withEtag(catalog.program(id));
  }

  @PatchMapping(
      path = "/admin/programs/{id}",
      version = ApiVersions.V1,
      consumes = MergePatch.MEDIA_TYPE)
  @RequiresPermission(Permission.PERSON_EDIT)
  ResponseEntity<Program> updateProgram(
      @PathVariable long id,
      @Parameter(in = ParameterIn.HEADER, description = "상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              content =
                  @Content(
                      mediaType = MergePatch.MEDIA_TYPE,
                      schema = @Schema(implementation = ProgramPatch.class)))
          @RequestBody
          JsonNode body,
      HttpServletRequest request) {
    MergePatch patch = MergePatch.of(body, Set.of("name"));
    String name =
        patch.has("name") ? patch.requiredText("name", 100) : catalog.program(id).program().name();
    return withEtag(catalog.renameProgram(AdminActor.require(request), id, ifMatch, name));
  }

  @DeleteMapping(path = "/admin/programs/{id}", version = ApiVersions.V1)
  @RequiresPermission(Permission.PERSON_EDIT)
  ResponseEntity<Void> deleteProgram(
      @PathVariable long id,
      @Parameter(in = ParameterIn.HEADER, description = "상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      HttpServletRequest request) {
    catalog.deleteProgram(AdminActor.require(request), id, ifMatch);
    return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
  }

  /** 고정 출연자를 통째로 바꾼다(FR-ADMIN-08). */
  @PutMapping(path = "/admin/programs/{id}/hosts", version = ApiVersions.V1)
  @RequiresPermission(Permission.PERSON_EDIT)
  ResponseEntity<Program> replaceHosts(
      @PathVariable long id,
      @Parameter(in = ParameterIn.HEADER, description = "상세에서 받은 ETag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      @Valid @RequestBody HostsRequest body,
      HttpServletRequest request) {
    return withEtag(
        catalog.replaceHosts(
            AdminActor.require(request),
            id,
            ifMatch,
            body.personIds().stream().map(String::strip).toList()));
  }

  private static ResponseEntity.BodyBuilder noStore() {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore());
  }

  private static ResponseEntity<Program> withEtag(ProgramDetail detail) {
    return noStore().eTag(detail.etag()).body(program(detail));
  }

  private static Person person(PersonRow row) {
    return new Person(
        row.publicId(),
        row.slug(),
        row.name(),
        row.publishedPlaces(),
        row.deletedAt(),
        CatalogAdminService.etag(row));
  }

  private static Channel channel(ChannelRow row) {
    return new Channel(
        row.id(),
        row.platformCode(),
        row.externalId(),
        row.handle(),
        row.name(),
        row.ownerPersonPublicId() == null
            ? null
            : new PersonRef(row.ownerPersonPublicId(), String.valueOf(row.ownerPersonName())),
        row.deletedAt(),
        CatalogAdminService.etag(row));
  }

  private static Program program(ProgramDetail detail) {
    var row = detail.program();
    return new Program(
        row.id(),
        row.channelId(),
        row.channelName(),
        row.name(),
        detail.hosts().stream().map(AdminCatalogController::ref).toList(),
        row.deletedAt(),
        detail.etag());
  }

  static PersonRef ref(PersonRefRow row) {
    return new PersonRef(row.publicId(), row.name());
  }

  private static @Nullable String matching(@Nullable String value, String regex, String field) {
    if (value != null && !value.matches(regex)) {
      throw new com.matfollow.shared.error.ApiException(
          com.matfollow.shared.error.ProblemCode.VALIDATION_FAILED, field + " 형식이 올바르지 않습니다.");
    }
    return value;
  }

  static String nfc(String value) {
    return Normalizer.normalize(value.strip(), Normalizer.Form.NFC);
  }

  static @Nullable String blankToNull(@Nullable String value) {
    return value == null || value.isBlank() ? null : nfc(value);
  }
}
