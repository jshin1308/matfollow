package com.matfollow.content.application;

import com.matfollow.content.VideoLinks;
import com.matfollow.content.VideoLinks.VideoLink;
import com.matfollow.content.persistence.ChannelRow;
import com.matfollow.content.persistence.ContentAdminMapper;
import com.matfollow.content.persistence.MediaInsert;
import com.matfollow.content.persistence.MediaRow;
import com.matfollow.content.persistence.PersonRefRow;
import com.matfollow.content.persistence.VisitMenuRow;
import com.matfollow.content.persistence.VisitRow;
import com.matfollow.place.PlaceCatalog;
import com.matfollow.place.PlaceCatalog.PlaceRef;
import com.matfollow.shared.audit.AuditTrail;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.id.PublicIds;
import com.matfollow.shared.security.AdminActor;
import com.matfollow.shared.web.Etags;
import com.matfollow.shared.web.PageTokens;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 콘텐츠와 근거 입력(FR-ADMIN-06~14, API 명세서 9.3). 공개는 근거마다 체크리스트를 거쳐 정한다(FR-ADMIN-11, POL-CONT-11). 영상의 모든
 * 근거를 정하면 영상 입력이 끝나고(done), 이어진 대기열 항목도 끝난다.
 */
@Service
@Transactional
public class MediaAdminService {

  private final ContentAdminMapper content;
  private final CatalogAdminService catalog;
  private final PlaceCatalog places;
  private final AuditTrail audit;

  public MediaAdminService(
      ContentAdminMapper content,
      CatalogAdminService catalog,
      PlaceCatalog places,
      AuditTrail audit) {
    this.content = content;
    this.catalog = catalog;
    this.places = places;
    this.audit = audit;
  }

  /** 콘텐츠 상세: 출연자와 근거(메뉴 포함). */
  public record MediaDetail(MediaRow media, List<PersonRefRow> people, List<VisitDetail> visits) {

    public String etag() {
      return Etags.of("media", media.id(), media.updatedAt());
    }
  }

  public record VisitDetail(VisitRow visit, List<VisitMenuRow> menus) {

    public String etag() {
      return Etags.of("visit", visit.id(), visit.updatedAt());
    }
  }

  public record MediaPage(List<MediaRow> items, String nextPageToken, long totalSize) {}

  /** 콘텐츠 등록·고치기 값. 제목·채널·게시일은 사람이 플레이어를 보고 확정한다(FR-ADMIN-07). */
  public record MediaInput(
      long channelId,
      @Nullable Long programId,
      @Nullable String title,
      LocalDate publishedOn,
      boolean sponsored,
      @Nullable String sponsorNote) {}

  /** 공개 체크리스트(FR-ADMIN-11, POL-CONT-11). 모두 참이어야 공개한다. */
  public record PublishChecklist(
      boolean placeIdentified,
      boolean sponsorshipChecked,
      boolean domestic,
      boolean noConflict,
      boolean originalSourceChecked) {

    boolean complete() {
      return placeIdentified
          && sponsorshipChecked
          && domestic
          && noConflict
          && originalSourceChecked;
    }
  }

  public record PersonRole(String personId, String role) {}

  public record Menu(String name, @Nullable String sizeCode) {}

  @Transactional(readOnly = true)
  public MediaPage list(
      @Nullable String status,
      @Nullable Long channelId,
      @Nullable String query,
      @Nullable Integer pageSize,
      @Nullable String token) {
    String q = CatalogAdminService.blank(query);
    String scope = "media|" + status + "|" + channelId + "|" + q;
    Long after = CatalogAdminService.afterId(PageTokens.decode(token, scope));
    int size = PageTokens.pageSize(pageSize);
    var page =
        CatalogAdminService.page(
            content.searchMedia(status, channelId, q, after, size + 1), size, scope, MediaRow::id);
    return new MediaPage(
        page.items(), page.nextPageToken(), content.countMedia(status, channelId, q));
  }

  @Transactional(readOnly = true)
  public MediaDetail get(String publicId) {
    MediaRow media = content.findMedia(publicId);
    if (media == null) {
      throw CatalogAdminService.notFound("콘텐츠");
    }
    return detail(media);
  }

  /**
   * 콘텐츠를 등록한다(FR-ADMIN-06·07). 주소를 해석해 같은 영상이 이미 있으면 409 {@code MEDIA_ALREADY_EXISTS}. 채널 주인과 프로그램
   * 고정 출연자를 출연자로 채운다(FR-ADMIN-08). 같은 영상의 대기열 항목을 이 콘텐츠에 잇는다.
   */
  public MediaDetail create(AdminActor actor, String url, MediaInput input) {
    VideoLink link = parse(url);
    String existing = content.findMediaPublicIdByExternal(link.platformCode(), link.externalId());
    if (existing != null) {
      throw mediaExists(existing);
    }
    validate(input);
    String publicId = PublicIds.next();
    long id =
        content.insertMedia(
            new MediaInsert(
                publicId,
                link.platformCode(),
                input.channelId(),
                input.programId(),
                link.externalId(),
                link.url(),
                input.title(),
                input.publishedOn(),
                input.sponsored(),
                input.sponsorNote(),
                actor.userId()));
    // 기본 출연자(FR-ADMIN-08): 채널 주인(본인 채널)과 프로그램 고정 출연자. 운영자가 화면에서 고친다.
    Set<String> hosts = new LinkedHashSet<>();
    ChannelRow channel = catalog.activeChannel(input.channelId());
    if (channel.ownerPersonPublicId() != null) {
      hosts.add(channel.ownerPersonPublicId());
    }
    if (input.programId() != null) {
      content.findProgramHosts(List.of(input.programId())).forEach(h -> hosts.add(h.publicId()));
    }
    for (String host : hosts) {
      content.insertMediaPerson(id, catalog.personId(host), "host", actor.userId());
    }
    content.attachIntakeToMedia(link.platformCode(), link.externalId(), id);
    audit.record(actor, "create", "media_items", publicId, null, Map.of("url", link.url()));
    return get(publicId);
  }

  public MediaDetail update(
      AdminActor actor, String publicId, @Nullable String ifMatch, MediaInput input) {
    MediaRow before = lockMedia(publicId, ifMatch);
    validate(input);
    content.updateMedia(
        before.id(),
        input.channelId(),
        input.programId(),
        input.title(),
        input.publishedOn(),
        input.sponsored(),
        input.sponsorNote(),
        actor.userId());
    MediaRow after = content.findMedia(publicId);
    audit.record(
        actor,
        "edit",
        "media_items",
        publicId,
        null,
        AuditTrail.change(snapshot(before), snapshot(after)));
    return detail(after);
  }

  /** 콘텐츠 출연자를 통째로 바꾼다(고정 출연자 + 게스트). */
  public MediaDetail replacePeople(
      AdminActor actor, String publicId, @Nullable String ifMatch, List<PersonRole> people) {
    MediaRow media = lockMedia(publicId, ifMatch);
    Set<String> seen = new HashSet<>();
    for (PersonRole person : people) {
      if (!seen.add(person.personId())) {
        throw new ApiException(ProblemCode.VALIDATION_FAILED, "같은 출연자가 두 번 있습니다.");
      }
    }
    List<PersonRefRow> before = content.findMediaPeople(media.id());
    content.deleteMediaPeople(media.id());
    for (PersonRole person : people) {
      content.insertMediaPerson(
          media.id(), catalog.personId(person.personId()), person.role(), actor.userId());
    }
    content.touchMedia(media.id(), actor.userId());
    audit.record(
        actor,
        "edit",
        "media_people",
        publicId,
        null,
        AuditTrail.change(
            before.stream().map(p -> p.publicId() + ":" + p.role()).toList(),
            people.stream().map(p -> p.personId() + ":" + p.role()).toList()));
    return get(publicId);
  }

  /** 영상 전체 제외(해외, 이해관계 등, POL-CONT-02). 정하지 않은 근거와 공개한 근거도 같은 사유로 제외한다. */
  public MediaDetail skip(
      AdminActor actor,
      String publicId,
      @Nullable String ifMatch,
      String reason,
      @Nullable String note) {
    MediaRow media = lockMedia(publicId, ifMatch);
    requireSkipReason(reason);
    for (VisitRow visit : content.findVisitsOfMedia(media.id())) {
      if (!"unlinked".equals(visit.status())) {
        content.updateVisitStatus(visit.id(), "skipped", reason, actor.userId());
      }
    }
    content.updateMediaStatus(media.id(), "skipped", reason, note, actor.userId());
    content.finishIntakeOfMedia(media.id(), "skipped");
    audit.record(actor, "skip", "media_items", publicId, null, Map.of("reason", reason));
    return get(publicId);
  }

  // 근거

  /** 가게를 연결해 근거 초안을 만든다(FR-ADMIN-09). 같은 가게가 이미 연결돼 있으면 409. */
  public VisitDetail linkPlace(
      AdminActor actor, String mediaPublicId, @Nullable String ifMatch, String placePublicId) {
    MediaRow media = lockMedia(mediaPublicId, ifMatch);
    if ("skipped".equals(media.status())) {
      throw new ApiException(ProblemCode.STATE_CONFLICT, "제외한 영상에는 가게를 연결할 수 없습니다.");
    }
    PlaceRef place =
        places
            .findActive(placePublicId)
            .orElseThrow(() ->
                new ApiException(
                    ProblemCode.BUSINESS_RULE_VIOLATION, "없는 가게입니다: " + placePublicId));
    if (content.findActiveVisit(media.id(), place.id()) != null) {
      throw new ApiException(ProblemCode.VISIT_ALREADY_LINKED, "이미 연결한 가게입니다.");
    }
    long id = content.insertVisit(place.id(), media.id(), actor.userId());
    syncMediaStatus(actor, media.id(), mediaPublicId);
    audit.record(
        actor,
        "create",
        "visits",
        id,
        null,
        Map.of("media", mediaPublicId, "place", placePublicId));
    return visit(id);
  }

  @Transactional(readOnly = true)
  public VisitDetail visit(long id) {
    VisitRow row = content.findVisit(id);
    if (row == null || row.deletedAt() != null) {
      throw CatalogAdminService.notFound("근거");
    }
    return new VisitDetail(row, content.findMenus(List.of(id)));
  }

  /** 장면 시각·요약·메모 고치기(FR-ADMIN-10). 요약은 운영자가 쓴 한 줄이고 영상 내용을 옮겨 적지 않는다. */
  public VisitDetail updateVisit(
      AdminActor actor,
      long id,
      @Nullable String ifMatch,
      @Nullable Integer sceneSec,
      @Nullable String summary,
      @Nullable String note) {
    VisitRow before = lockVisit(id, ifMatch);
    content.updateVisit(id, sceneSec, summary, note, actor.userId());
    Map<String, @Nullable Object> beforeValues = new LinkedHashMap<>();
    beforeValues.put("sceneSec", before.sceneSec());
    beforeValues.put("summary", before.summary());
    Map<String, @Nullable Object> afterValues = new LinkedHashMap<>();
    afterValues.put("sceneSec", sceneSec);
    afterValues.put("summary", summary);
    audit.record(actor, "edit", "visits", id, null, AuditTrail.change(beforeValues, afterValues));
    return visit(id);
  }

  public VisitDetail replaceMenus(
      AdminActor actor, long id, @Nullable String ifMatch, List<Menu> menus) {
    lockVisit(id, ifMatch);
    for (Menu menu : menus) {
      if (menu.sizeCode() != null && !content.isActiveCode("menu_size", menu.sizeCode())) {
        throw new ApiException(ProblemCode.VALIDATION_FAILED, "없는 메뉴 크기 코드입니다: " + menu.sizeCode());
      }
    }
    List<String> before = content.findMenus(List.of(id)).stream().map(VisitMenuRow::name).toList();
    content.deleteMenus(id);
    for (int i = 0; i < menus.size(); i++) {
      content.insertMenu(id, menus.get(i).name(), menus.get(i).sizeCode(), i, actor.userId());
    }
    content.touchVisit(id, actor.userId());
    audit.record(
        actor,
        "edit",
        "visit_menus",
        id,
        null,
        AuditTrail.change(before, menus.stream().map(Menu::name).toList()));
    return visit(id);
  }

  /** 체크리스트를 거쳐 근거를 공개한다(FR-ADMIN-11). 하나라도 빠지면 422. */
  public VisitDetail publish(
      AdminActor actor, long id, @Nullable String ifMatch, PublishChecklist checklist) {
    VisitRow visit = lockVisit(id, ifMatch);
    if (!checklist.complete()) {
      throw new ApiException(
          ProblemCode.PUBLISH_CHECKLIST_INCOMPLETE,
          "체크리스트를 모두 확인해야 공개할 수 있습니다(가게 특정, 광고 표시, 국내 가게, 이해관계 없음, 원 채널 영상).");
    }
    MediaRow media = content.findMedia(visit.mediaPublicId());
    if (media == null || media.deletedAt() != null || "skipped".equals(media.status())) {
      throw new ApiException(ProblemCode.STATE_CONFLICT, "제외한 영상의 근거는 공개할 수 없습니다.");
    }
    if (places.findActive(visit.placePublicId()).filter(PlaceRef::located).isEmpty()) {
      throw new ApiException(
          ProblemCode.PLACE_NOT_PUBLISHABLE, "좌표가 없거나 삭제 표시한 가게의 근거는 공개할 수 없습니다.");
    }
    if (!"draft".equals(visit.status()) && !"skipped".equals(visit.status())) {
      throw new ApiException(ProblemCode.STATE_CONFLICT, "공개할 수 없는 상태입니다: " + visit.status());
    }
    content.updateVisitStatus(id, "published", null, actor.userId());
    syncMediaStatus(actor, visit.mediaItemId(), visit.mediaPublicId());
    audit.record(actor, "publish", "visits", id, null, Map.of("checklist", checklist));
    return visit(id);
  }

  /** 이 가게만 제외(특정 불가 등). 사유는 공통 코드 {@code skip_reason}. */
  public VisitDetail skipVisit(AdminActor actor, long id, @Nullable String ifMatch, String reason) {
    VisitRow visit = lockVisit(id, ifMatch);
    requireSkipReason(reason);
    if ("unlinked".equals(visit.status())) {
      throw new ApiException(ProblemCode.STATE_CONFLICT, "해제한 근거입니다.");
    }
    content.updateVisitStatus(id, "skipped", reason, actor.userId());
    syncMediaStatus(actor, visit.mediaItemId(), visit.mediaPublicId());
    audit.record(actor, "skip", "visits", id, null, Map.of("reason", reason));
    return visit(id);
  }

  /** 연결 오류로 해제한다(지우지 않고 남김, FR-ADMIN-14). */
  public VisitDetail unlink(AdminActor actor, long id, @Nullable String ifMatch, String reason) {
    VisitRow visit = lockVisit(id, ifMatch);
    requireSkipReason(reason);
    if ("unlinked".equals(visit.status())) {
      throw new ApiException(ProblemCode.STATE_CONFLICT, "이미 해제한 근거입니다.");
    }
    content.updateVisitStatus(id, "unlinked", reason, actor.userId());
    syncMediaStatus(actor, visit.mediaItemId(), visit.mediaPublicId());
    audit.record(actor, "unlink", "visits", id, null, Map.of("reason", reason));
    return visit(id);
  }

  /** 정하지 않은 근거가 남았으면 입력 중(draft), 다 정했으면 입력 끝(done)으로 맞추고 대기열 항목을 끝낸다. */
  private void syncMediaStatus(AdminActor actor, long mediaId, String mediaPublicId) {
    MediaRow media = content.findMedia(mediaPublicId);
    if (media == null || "skipped".equals(media.status())) {
      return;
    }
    List<VisitRow> visits = content.findVisitsOfMedia(mediaId);
    boolean anyDraft = visits.stream().anyMatch(v -> "draft".equals(v.status()));
    String status = (!visits.isEmpty() && !anyDraft) ? "done" : "draft";
    if (!status.equals(media.status())) {
      content.updateMediaStatus(mediaId, status, null, null, actor.userId());
    } else {
      content.touchMedia(mediaId, actor.userId());
    }
    if ("done".equals(status)) {
      boolean anyPublished = visits.stream().anyMatch(v -> "published".equals(v.status()));
      content.finishIntakeOfMedia(mediaId, anyPublished ? "published" : "skipped");
    }
  }

  private void requireSkipReason(String reason) {
    if (!content.isActiveCode("skip_reason", reason)) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "없는 제외 사유입니다: " + reason);
    }
  }

  private void validate(MediaInput input) {
    catalog.activeChannel(input.channelId());
    if (input.programId() != null) {
      catalog.checkProgramOf(input.programId(), input.channelId());
    }
    if (input.publishedOn().isAfter(LocalDate.now().plusDays(1))) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "게시일은 오늘 이전이어야 합니다.");
    }
    if (!input.sponsored() && input.sponsorNote() != null) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "광고 표시가 없으면 광고 메모를 넣지 않습니다.");
    }
  }

  private MediaRow lockMedia(String publicId, @Nullable String ifMatch) {
    MediaRow media = content.lockMedia(publicId);
    if (media == null || media.deletedAt() != null) {
      throw CatalogAdminService.notFound("콘텐츠");
    }
    Etags.requireMatch(ifMatch, Etags.of("media", media.id(), media.updatedAt()));
    return media;
  }

  private VisitRow lockVisit(long id, @Nullable String ifMatch) {
    VisitRow visit = content.lockVisit(id);
    if (visit == null || visit.deletedAt() != null) {
      throw CatalogAdminService.notFound("근거");
    }
    Etags.requireMatch(ifMatch, Etags.of("visit", visit.id(), visit.updatedAt()));
    return visit;
  }

  private MediaDetail detail(MediaRow media) {
    List<VisitRow> visits = content.findVisitsOfMedia(media.id());
    List<VisitMenuRow> menus =
        visits.isEmpty()
            ? List.of()
            : content.findMenus(visits.stream().map(VisitRow::id).toList());
    return new MediaDetail(
        media,
        content.findMediaPeople(media.id()),
        visits.stream()
            .map(
                v -> new VisitDetail(v, menus.stream().filter(m -> m.visitId() == v.id()).toList()))
            .toList());
  }

  /** 같은 영상이 이미 있음(409, 응답의 {@code existing.publicId}로 그 콘텐츠를 알린다). */
  static ApiException mediaExists(String publicId) {
    return new ApiException(
        ProblemCode.MEDIA_ALREADY_EXISTS,
        "이미 등록된 영상입니다: " + publicId,
        Map.of("existing", Map.of("publicId", publicId)));
  }

  static VideoLink parse(String url) {
    return VideoLinks.parse(url)
        .orElseThrow(() ->
            new ApiException(
                ProblemCode.UNSUPPORTED_URL,
                "지원하지 않는 주소입니다. YouTube 영상 주소(youtube.com/watch?v=, youtu.be/, /shorts/)를 넣으세요."));
  }

  private static Map<String, @Nullable Object> snapshot(@Nullable MediaRow media) {
    Map<String, @Nullable Object> values = new LinkedHashMap<>();
    if (media == null) {
      return values;
    }
    values.put("channelId", media.channelId());
    values.put("programId", media.programId());
    values.put("title", media.title());
    values.put("publishedOn", media.publishedOn().toString());
    values.put("sponsored", media.sponsored());
    values.put("sponsorNote", media.sponsorNote());
    return values;
  }
}
