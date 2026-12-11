package com.matfollow.place.application;

import com.matfollow.place.PlaceCatalog;
import com.matfollow.place.persistence.LicensePlaceRow;
import com.matfollow.place.persistence.PlaceAdminMapper;
import com.matfollow.place.persistence.PlaceHourRow;
import com.matfollow.place.persistence.PlaceInsert;
import com.matfollow.place.persistence.PlaceLinkRow;
import com.matfollow.place.persistence.PlaceListRow;
import com.matfollow.place.persistence.PlaceNameRow;
import com.matfollow.place.persistence.PlaceRow;
import com.matfollow.place.persistence.PlaceStatusEventRow;
import com.matfollow.place.persistence.PlaceUpdate;
import com.matfollow.shared.audit.AuditTrail;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.id.PublicIds;
import com.matfollow.shared.security.AdminActor;
import com.matfollow.shared.text.Slugs;
import com.matfollow.shared.web.Etags;
import com.matfollow.shared.web.PageTokens;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자 가게 관리(FR-ADMIN-09·15·19, API 명세서 9.4). 가게는 인허가에서 고르거나 직접 등록하고, 고친 내용은 활동 기록에 남긴다. 딸린
 * 행(영업시간·링크· 별칭)을 바꾸면 가게 행의 {@code updated_at}을 함께 바꿔 ETag가 달라지게 한다(API 명세서 5장).
 */
@Service
@Transactional
public class PlaceAdminService implements PlaceCatalog {

  static final int SLUG_MAX = 120;
  static final String TABLE = "places";

  /** 직접 등록할 때 같은 이름의 인허가 식당이 이 거리 안에 있으면 중복으로 본다. */
  static final int DUPLICATE_METERS = 100;

  private final PlaceAdminMapper places;
  private final AuditTrail audit;

  public PlaceAdminService(PlaceAdminMapper places, AuditTrail audit) {
    this.places = places;
    this.audit = audit;
  }

  /** 가게 상세(관리자용). 공개 여부와 무관하게 준다. */
  public record PlaceDetail(
      PlaceRow place,
      List<PlaceHourRow> hours,
      List<PlaceLinkRow> links,
      List<PlaceNameRow> names,
      List<PlaceStatusEventRow> statusEvents) {

    public String etag() {
      return Etags.of(place.id(), place.updatedAt());
    }
  }

  /** 목록 한 쪽. */
  public record PlacePage(List<PlaceListRow> items, String nextPageToken, long totalSize) {}

  /** 직접 등록 값. 좌표는 지도에서 찍은 핀(경도·위도). */
  public record ManualPlace(
      String name,
      String address,
      double longitude,
      double latitude,
      @Nullable String adminArea,
      @Nullable String locality,
      @Nullable String sigunguCode,
      boolean confirmedNotInLicense) {}

  /** 기본 정보 고치기. null인 칸은 그대로 둔다({@code clear*}가 참이면 지운다). */
  public record PlaceChange(
      @Nullable String name,
      @Nullable String address,
      @Nullable Double longitude,
      @Nullable Double latitude,
      boolean setAdminArea,
      @Nullable String adminArea,
      boolean setLocality,
      @Nullable String locality,
      boolean setSigunguCode,
      @Nullable String sigunguCode,
      boolean setFoodGroup,
      @Nullable String foodGroup,
      boolean setOwnerChangedOn,
      @Nullable LocalDate ownerChangedOn,
      boolean verifiedNow) {}

  @Transactional(readOnly = true)
  public PlacePage list(
      @Nullable String query,
      @Nullable String status,
      boolean deleted,
      @Nullable Integer pageSize,
      @Nullable String pageToken) {
    String key = searchKey(query);
    String scope = "places|" + key + "|" + status + "|" + deleted;
    List<String> after = PageTokens.decode(pageToken, scope);
    int size = PageTokens.pageSize(pageSize);
    Long afterId = after == null ? null : parseId(after.getFirst());
    List<PlaceListRow> rows = places.search(key, status, deleted, afterId, size + 1);
    String next = "";
    if (rows.size() > size) {
      rows = rows.subList(0, size);
      next = PageTokens.encode(scope, List.of(Long.toString(rows.getLast().id())));
    }
    return new PlacePage(rows, next, places.count(key, status, deleted));
  }

  @Transactional(readOnly = true)
  public PlaceDetail get(String publicId) {
    return detail(require(places.findByPublicId(publicId)));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<PlaceRef> findActive(String publicId) {
    PlaceRow row = places.findByPublicId(publicId);
    if (row == null || row.deletedAt() != null) {
      return Optional.empty();
    }
    return Optional.of(
        new PlaceRef(row.id(), row.publicId(), row.name(), row.address(), row.longitude() != null));
  }

  /** 주소 비교에 쓸 글자: 공백을 모두 뺀다. 이보다 짧으면 너무 많은 곳과 맞아 찾지 않는다. */
  static final int IMPORT_ADDRESS_MIN = 6;

  @Override
  public ImportMatch matchForImport(AdminActor actor, String name, String address) {
    String addressKey = address.replaceAll("\\s", "");
    if (addressKey.length() < IMPORT_ADDRESS_MIN) {
      return new ImportMatch(null, "주소를 도로명과 건물 번호까지 적어 주세요.");
    }
    List<String> ours = places.findActiveByNameAndAddress(name, addressKey);
    if (ours.size() > 1) {
      return new ImportMatch(null, "같은 상호·주소의 가게가 여러 곳입니다. 직접 연결해 주세요.");
    }
    if (ours.size() == 1) {
      return new ImportMatch(findActive(ours.getFirst()).orElseThrow(), null);
    }
    List<String> licenses = places.findOpenLicenseByNameAndAddress(name, addressKey);
    if (licenses.isEmpty()) {
      return new ImportMatch(null, "가게를 찾지 못했습니다. 가게를 먼저 등록한 뒤 다시 올려 주세요.");
    }
    if (licenses.size() > 1) {
      return new ImportMatch(null, "같은 상호·주소의 인허가 식당이 여러 곳입니다. 직접 연결해 주세요.");
    }
    String linked = places.findActivePublicIdByLicense(licenses.getFirst());
    String publicId =
        linked != null ? linked : createFromLicense(actor, licenses.getFirst()).place().publicId();
    return new ImportMatch(findActive(publicId).orElseThrow(), null);
  }

  /** 인허가 식당 검색(가게 연결 때 우리 가게와 함께 찾는다, FR-ADMIN-09). */
  @Transactional(readOnly = true)
  public List<LicensePlaceRow> searchLicense(String query, @Nullable Boolean open, int limit) {
    String key = searchKey(query);
    if (key == null) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "검색어를 넣으세요.");
    }
    return places.searchLicensePlaces(key, open, limit);
  }

  /** 인허가 식당을 우리 가게로 등록한다. 이미 등록돼 있으면 409 {@code ALREADY_EXISTS}. */
  public PlaceDetail createFromLicense(AdminActor actor, String mgmtNo) {
    LicensePlaceRow license = places.findLicensePlace(mgmtNo);
    if (license == null) {
      throw new ApiException(ProblemCode.NOT_FOUND, "인허가 관리번호를 찾을 수 없습니다.");
    }
    if (license.linkedPlacePublicId() != null) {
      throw new ApiException(
          ProblemCode.LICENSE_ALREADY_LINKED,
          "이미 등록된 가게입니다: " + license.linkedPlacePublicId(),
          Map.of("existing", Map.of("publicId", license.linkedPlacePublicId())));
    }
    String address =
        license.roadAddress() != null && !license.roadAddress().isBlank()
            ? license.roadAddress()
            : license.jibunAddress();
    if (address == null || address.isBlank()) {
      throw new ApiException(ProblemCode.BUSINESS_RULE_VIOLATION, "인허가에 주소가 없어 직접 등록으로 넣어야 합니다.");
    }
    var region = KoreanRegions.of(address);
    String publicId = PublicIds.next();
    long id =
        places.insertPlace(
            new PlaceInsert(
                publicId,
                Slugs.of(license.name(), SLUG_MAX),
                "license",
                license.mgmtNo(),
                license.name(),
                region.adminArea(),
                region.locality(),
                null,
                address,
                license.longitude(),
                license.latitude(),
                license.longitude() == null ? null : "license",
                license.serviceCode(),
                actor.userId()));
    // 새 가게는 기본이 영업 중(open)이다. 이미 폐업한 인허가면 폐업일로 이력을 남겨 상태를 맞춘다. 영업 중 이력을 오늘 날짜로 넣으면
    // 나중에 그보다 앞선 폐업일을 기록할 때 가장 최근 행이 되지 못하므로 넣지 않는다.
    if (!license.open()) {
      LocalDate closed = license.closedOn() != null ? license.closedOn() : LocalDate.now();
      places.insertStatusEvent(id, "closed", "license", closed, "인허가 " + mgmtNo + " 폐업", null);
    }
    audit.record(actor, "create", TABLE, publicId, null, Map.of("licenseMgmtNo", mgmtNo));
    return get(publicId);
  }

  /**
   * 인허가에 없는 가게를 직접 등록한다(FR-ADMIN-09). 먼저 같은 이름의 인허가 식당이 근처에 있는지 보고, 있으면 409 {@code ALREADY_EXISTS}로
   * 인허가에서 고르게 한다. 운영자가 다른 가게임을 확인했으면({@code confirmedNotInLicense}) 그대로 등록한다.
   */
  public PlaceDetail createManual(AdminActor actor, ManualPlace input) {
    String key = searchKey(input.name());
    if (key != null && !input.confirmedNotInLicense()) {
      List<LicensePlaceRow> duplicates =
          places.findNearbyLicenseDuplicates(
              key, input.longitude(), input.latitude(), DUPLICATE_METERS);
      if (!duplicates.isEmpty()) {
        throw new ApiException(
            ProblemCode.ALREADY_EXISTS,
            "인허가에 같은 가게가 있습니다: " + duplicates.getFirst().mgmtNo() + ". 인허가에서 고르거나 다른 가게임을 확인하세요.");
      }
    }
    var region = KoreanRegions.of(input.address());
    String publicId = PublicIds.next();
    places.insertPlace(
        new PlaceInsert(
            publicId,
            Slugs.of(input.name(), SLUG_MAX),
            "manual",
            null,
            input.name(),
            input.adminArea() != null ? input.adminArea() : region.adminArea(),
            input.locality() != null ? input.locality() : region.locality(),
            input.sigunguCode(),
            input.address(),
            input.longitude(),
            input.latitude(),
            "manual",
            null,
            actor.userId()));
    audit.record(actor, "create", TABLE, publicId, null, Map.of("source", "manual"));
    return get(publicId);
  }

  public PlaceDetail update(
      AdminActor actor, String publicId, @Nullable String ifMatch, PlaceChange change) {
    PlaceRow before = lock(publicId, ifMatch);
    String name = change.name() != null ? change.name() : before.name();
    boolean moved = change.longitude() != null;
    if (moved != (change.latitude() != null)) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "경도와 위도는 함께 보내야 합니다.");
    }
    places.updatePlace(
        new PlaceUpdate(
            before.id(),
            Slugs.of(name, SLUG_MAX),
            name,
            change.setAdminArea() ? change.adminArea() : before.adminArea(),
            change.setLocality() ? change.locality() : before.locality(),
            change.setSigunguCode() ? change.sigunguCode() : before.sigunguCode(),
            change.address() != null ? change.address() : before.address(),
            moved ? change.longitude() : before.longitude(),
            moved ? change.latitude() : before.latitude(),
            moved ? "manual" : before.coordSource(),
            before.businessType(),
            change.setFoodGroup() ? change.foodGroup() : before.foodGroup(),
            change.verifiedNow() ? Instant.now() : before.verifiedAt(),
            change.setOwnerChangedOn() ? change.ownerChangedOn() : before.ownerChangedOn(),
            actor.userId()));
    PlaceRow after = require(places.findByPublicId(publicId));
    audit.record(
        actor, "edit", TABLE, publicId, null, AuditTrail.change(snapshot(before), snapshot(after)));
    return detail(after);
  }

  /** 영업시간을 통째로 바꾼다(가게 시간대 기준, FR-PLACE-05). */
  public PlaceDetail replaceHours(
      AdminActor actor, String publicId, @Nullable String ifMatch, List<PlaceHourRow> hours) {
    PlaceRow place = lock(publicId, ifMatch);
    for (PlaceHourRow hour : hours) {
      validateHour(hour);
    }
    List<PlaceHourRow> before = places.findHours(place.id());
    places.deleteHours(place.id());
    hours.forEach(hour -> places.insertHour(place.id(), hour, actor.userId()));
    return touched(actor, place, "place_hours", before, hours);
  }

  /** 외부 링크를 통째로 바꾼다. 서비스마다 하나, https와 서비스별 도메인만(POL-PLACE-02). */
  public PlaceDetail replaceLinks(
      AdminActor actor, String publicId, @Nullable String ifMatch, List<PlaceLinkRow> links) {
    PlaceRow place = lock(publicId, ifMatch);
    Set<String> services = new HashSet<>();
    List<PlaceLinkRow> checked = new ArrayList<>();
    for (PlaceLinkRow link : links) {
      if (!services.add(link.service())) {
        throw new ApiException(
            ProblemCode.VALIDATION_FAILED, "같은 서비스의 링크는 하나만 둘 수 있습니다: " + link.service());
      }
      String kind = PlaceLinkRules.kindOf(link.service(), link.url());
      checked.add(new PlaceLinkRow(kind, link.service(), link.externalId(), link.url()));
    }
    List<PlaceLinkRow> before = places.findLinks(place.id());
    places.deleteLinks(place.id());
    checked.forEach(link -> places.insertLink(place.id(), link, actor.userId()));
    return touched(actor, place, "place_links", before, checked);
  }

  /** 별칭·번역 이름을 통째로 바꾼다. 검색이 함께 본다(FR-SEARCH-01). */
  public PlaceDetail replaceNames(
      AdminActor actor, String publicId, @Nullable String ifMatch, List<PlaceNameRow> names) {
    PlaceRow place = lock(publicId, ifMatch);
    Set<String> seen = new HashSet<>();
    for (PlaceNameRow name : names) {
      if (!seen.add(name.kind() + "|" + name.name())) {
        throw new ApiException(ProblemCode.VALIDATION_FAILED, "같은 이름이 두 번 있습니다: " + name.name());
      }
      if ("translation".equals(name.kind()) == (name.lang() == null)) {
        throw new ApiException(ProblemCode.VALIDATION_FAILED, "번역 이름에만 언어(lang)를 넣습니다.");
      }
    }
    List<PlaceNameRow> before = places.findNames(place.id());
    places.deleteNames(place.id());
    names.forEach(name -> places.insertName(place.id(), name, actor.userId()));
    return touched(actor, place, "place_names", before, names);
  }

  /** 삭제 표시(휴지통). 근거와 이력은 남는다(FR-ADMIN-36). */
  public void delete(AdminActor actor, String publicId, @Nullable String ifMatch) {
    PlaceRow place = lock(publicId, ifMatch);
    places.markDeleted(place.id(), actor.userId());
    audit.record(actor, "delete", TABLE, publicId);
  }

  /** 영업 상태 확인 기록(FR-ADMIN-19). 이력은 쌓기만 하고, 가게의 상태는 가장 최근 행으로 DB 트리거가 맞춘다. 확인하면 마지막 확인일도 오늘로 바꾼다. */
  public PlaceDetail recordStatus(
      AdminActor actor,
      String publicId,
      String status,
      LocalDate observedOn,
      @Nullable String evidence) {
    // 상태 이력은 쌓기만 하는 사실이라 덮어쓸 값이 없어 If-Match를 받지 않는다.
    PlaceRow place = lockActive(publicId);
    if (observedOn.isAfter(LocalDate.now().plusDays(1))) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "확인한 날은 오늘 이전이어야 합니다.");
    }
    places.insertStatusEvent(place.id(), status, "admin", observedOn, evidence, actor.userId());
    PlaceRow refreshed = require(places.findByPublicId(publicId));
    places.updatePlace(
        new PlaceUpdate(
            refreshed.id(),
            refreshed.slug(),
            refreshed.name(),
            refreshed.adminArea(),
            refreshed.locality(),
            refreshed.sigunguCode(),
            refreshed.address(),
            refreshed.longitude(),
            refreshed.latitude(),
            refreshed.coordSource(),
            refreshed.businessType(),
            refreshed.foodGroup(),
            Instant.now(),
            refreshed.ownerChangedOn(),
            actor.userId()));
    Map<String, Object> detail = new LinkedHashMap<>();
    detail.put("status", status);
    detail.put("observedOn", observedOn.toString());
    audit.record(actor, "status", TABLE, publicId, null, detail);
    return get(publicId);
  }

  private PlaceDetail touched(
      AdminActor actor, PlaceRow place, String table, Object before, Object after) {
    places.touch(place.id(), actor.userId());
    audit.record(actor, "edit", table, place.publicId(), null, AuditTrail.change(before, after));
    return get(place.publicId());
  }

  private PlaceRow lock(String publicId, @Nullable String ifMatch) {
    PlaceRow place = lockActive(publicId);
    Etags.requireMatch(ifMatch, Etags.of(place.id(), place.updatedAt()));
    return place;
  }

  private PlaceRow lockActive(String publicId) {
    PlaceRow place = places.lockByPublicId(publicId);
    if (place == null || place.deletedAt() != null) {
      throw new ApiException(ProblemCode.NOT_FOUND, "가게를 찾을 수 없습니다.");
    }
    return place;
  }

  private PlaceDetail detail(PlaceRow place) {
    return new PlaceDetail(
        place,
        places.findHours(place.id()),
        places.findLinks(place.id()),
        places.findNames(place.id()),
        places.findStatusEvents(place.id()));
  }

  private static PlaceRow require(@Nullable PlaceRow row) {
    if (row == null) {
      throw new ApiException(ProblemCode.NOT_FOUND, "가게를 찾을 수 없습니다.");
    }
    return row;
  }

  private static void validateHour(PlaceHourRow hour) {
    if (hour.weekday() < 1 || hour.weekday() > 7) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "요일은 1(월)~7(일)입니다.");
    }
    if (hour.dayOff()) {
      if (hour.opensAt() != null || hour.closesAt() != null) {
        throw new ApiException(ProblemCode.VALIDATION_FAILED, "휴무일에는 여는·닫는 시각을 넣지 않습니다.");
      }
      return;
    }
    LocalTime opens = hour.opensAt();
    LocalTime closes = hour.closesAt();
    if (opens == null || closes == null) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "여는 시각과 닫는 시각을 넣으세요.");
    }
    if (!hour.closesNextDay() && !closes.isAfter(opens)) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "닫는 시각이 여는 시각보다 이르면 '다음 날 닫음'을 켜세요.");
    }
  }

  private static Map<String, @Nullable Object> snapshot(PlaceRow row) {
    Map<String, @Nullable Object> values = new LinkedHashMap<>();
    values.put("name", row.name());
    values.put("address", row.address());
    values.put("longitude", row.longitude());
    values.put("latitude", row.latitude());
    values.put("adminArea", row.adminArea());
    values.put("locality", row.locality());
    values.put("sigunguCode", row.sigunguCode());
    values.put("foodGroup", row.foodGroup());
    values.put(
        "ownerChangedOn", row.ownerChangedOn() == null ? null : row.ownerChangedOn().toString());
    values.put("verifiedAt", row.verifiedAt() == null ? null : row.verifiedAt().toString());
    return values;
  }

  /** 검색어. DB가 {@code app.search_key}로 공백·기호를 빼고 소문자로 맞춘다. 비면 null. */
  static @Nullable String searchKey(@Nullable String query) {
    if (query == null || query.isBlank()) {
      return null;
    }
    return java.text.Normalizer.normalize(query.strip(), java.text.Normalizer.Form.NFC);
  }

  private static long parseId(String value) {
    try {
      return Long.parseLong(value);
    } catch (NumberFormatException ex) {
      throw new ApiException(ProblemCode.INVALID_PAGE_TOKEN, "pageToken이 올바르지 않습니다.");
    }
  }
}
