package com.matfollow.content.application;

import com.matfollow.content.VideoLinks;
import com.matfollow.content.VideoLinks.VideoLink;
import com.matfollow.content.persistence.PublicChannelRow;
import com.matfollow.content.persistence.PublicHourRow;
import com.matfollow.content.persistence.PublicLinkRow;
import com.matfollow.content.persistence.PublicMapper;
import com.matfollow.content.persistence.PublicMediaRow;
import com.matfollow.content.persistence.PublicPersonRow;
import com.matfollow.content.persistence.PublicPlaceRow;
import com.matfollow.content.persistence.PublicVisitRow;
import com.matfollow.content.persistence.SitemapRow;
import com.matfollow.content.persistence.VisitMenuRow;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 공개 화면 읽기(API 명세서 8.2·8.3, 설계 문서 F-07·F-08, 결정 기록 0031). 공개하지 않는 자원은 있는지 드러내지 않고 404다. */
@Service
@Transactional(readOnly = true)
public class PublicCatalogService {

  /** 핀 한 번에 주는 최대 수(API 명세서 8.2). */
  public static final int PIN_LIMIT = 1000;

  /** 지역 페이지가 검색에 나가는 검색 노출 기준 가게 수(POL-DISP-05). */
  public static final int AREA_INDEX_MINIMUM = 5;

  static final int NEARBY_LIMIT = 5;
  static final int SEARCH_LIMIT = 20;

  private final PublicMapper mapper;

  public PublicCatalogService(PublicMapper mapper) {
    this.mapper = mapper;
  }

  /** 지도 영역(WGS84). */
  public record Bbox(double west, double south, double east, double north) {}

  public record Pins(List<PublicPlaceRow> places, boolean truncated) {}

  /** 근거 한 건과 메뉴·출연자. */
  public record Visit(
      PublicVisitRow visit, List<VisitMenuRow> menus, List<PublicPersonRow> people) {}

  public record PlaceDetail(
      PublicPlaceRow place,
      List<PublicHourRow> hours,
      List<PublicLinkRow> links,
      List<Visit> visits,
      List<PublicPlaceRow> nearby) {}

  public record MediaDetail(
      PublicMediaRow media,
      List<PublicPersonRow> people,
      List<PublicPlaceRow> places,
      List<Visit> visits) {}

  public record PersonDetail(
      PublicPersonRow person, List<PublicChannelRow> channels, List<PublicPlaceRow> places) {

    /** 검색엔진에 내보낼지(POL-DISP-05, POL-NAME-07). */
    public boolean indexable() {
      return "public".equals(person.visibility())
          && places.stream().anyMatch(PublicPlaceRow::indexable);
    }
  }

  public record Area(
      String sigunguCode, String name, List<PublicPlaceRow> places, boolean truncated) {

    public boolean indexable() {
      return places.stream().filter(PublicPlaceRow::indexable).count() >= AREA_INDEX_MINIMUM;
    }
  }

  public record SearchResult(
      List<PublicPlaceRow> places, List<PublicPersonRow> people, List<PublicChannelRow> channels) {}

  public Pins pins(
      Bbox box, @Nullable String personId, @Nullable String foodGroup, boolean openNow) {
    List<PublicPlaceRow> rows =
        mapper.findPins(
            box.west(),
            box.south(),
            box.east(),
            box.north(),
            personId,
            foodGroup,
            openNow,
            PIN_LIMIT + 1);
    return rows.size() > PIN_LIMIT
        ? new Pins(rows.subList(0, PIN_LIMIT), true)
        : new Pins(rows, false);
  }

  public PlaceDetail place(String publicId) {
    PublicPlaceRow place = mapper.findPlace(publicId);
    if (place == null) {
      throw notFound();
    }
    List<PublicVisitRow> visits = mapper.findVisits(place.id(), null);
    return new PlaceDetail(
        place,
        mapper.findHours(place.id()),
        mapper.findLinks(place.id()),
        withDetails(visits),
        "closed".equals(place.status()) ? mapper.findNearby(place.id(), NEARBY_LIMIT) : List.of());
  }

  public MediaDetail media(String publicId) {
    PublicMediaRow media = mapper.findMedia(publicId);
    if (media == null) {
      throw notFound();
    }
    List<PublicPlaceRow> places = mapper.findPlacesOfMedia(media.id());
    if (places.isEmpty()) {
      throw notFound();
    }
    List<Long> placeIds = places.stream().map(PublicPlaceRow::id).toList();
    List<PublicVisitRow> visits =
        mapper.findVisits(null, media.id()).stream()
            .filter(v -> placeIds.contains(v.placeId()))
            .toList();
    return new MediaDetail(
        media, mapper.findPeopleOfMedia(List.of(media.id())), places, withDetails(visits));
  }

  /** 영상 주소로 찾기(F-01·F-09). 해석할 수 없으면 400 {@code UNSUPPORTED_URL}, 없거나 공개 근거가 없으면 404. */
  public MediaDetail lookup(String url) {
    VideoLink link =
        VideoLinks.parse(url)
            .orElseThrow(
                () -> new ApiException(ProblemCode.UNSUPPORTED_URL, "YouTube 영상 주소만 찾을 수 있습니다."));
    String publicId = mapper.findMediaPublicIdByExternal(link.platformCode(), link.externalId());
    if (publicId == null) {
      throw notFound();
    }
    return media(publicId);
  }

  public PersonDetail person(String publicId) {
    PublicPersonRow person = mapper.findPerson(publicId);
    if (person == null) {
      throw notFound();
    }
    List<PublicPlaceRow> places = mapper.findPlacesOfPerson(person.id(), PIN_LIMIT);
    if (places.isEmpty()) {
      throw notFound();
    }
    return new PersonDetail(person, mapper.findChannelsOfPerson(person.id()), places);
  }

  public Area area(String sigunguCode) {
    List<PublicPlaceRow> rows = mapper.findAreaPlaces(sigunguCode, PIN_LIMIT + 1);
    if (rows.isEmpty()) {
      throw notFound();
    }
    // 지역 이름은 그 지역 가게 주소의 시·도와 시·군·구 중 가장 많은 것(코드표를 따로 두지 않는다).
    // 수가 같으면 가나다 앞의 것(사이트맵 쿼리의 mode()와 같은 규칙).
    String name =
        rows.stream()
            .filter(r -> r.adminArea() != null)
            .collect(
                Collectors.groupingBy(
                    r -> r.locality() == null ? r.adminArea() : r.adminArea() + " " + r.locality(),
                    Collectors.counting()))
            .entrySet()
            .stream()
            .max(
                Map.Entry.<String, Long>comparingByValue()
                    .thenComparing(Map.Entry::getKey, Comparator.reverseOrder()))
            .map(Map.Entry::getKey)
            .orElse(sigunguCode);
    boolean truncated = rows.size() > PIN_LIMIT;
    return new Area(sigunguCode, name, truncated ? rows.subList(0, PIN_LIMIT) : rows, truncated);
  }

  public SearchResult search(String query, boolean places, boolean people, boolean channels) {
    return new SearchResult(
        places ? mapper.searchPlaces(query, SEARCH_LIMIT) : List.of(),
        people ? mapper.searchPeople(query, SEARCH_LIMIT) : List.of(),
        channels ? mapper.searchChannels(query, SEARCH_LIMIT) : List.of());
  }

  public List<SitemapRow> sitemapEntries() {
    return mapper.findSitemapEntries(AREA_INDEX_MINIMUM);
  }

  private List<Visit> withDetails(List<PublicVisitRow> visits) {
    if (visits.isEmpty()) {
      return List.of();
    }
    Map<Long, List<VisitMenuRow>> menus =
        mapper.findMenus(visits.stream().map(PublicVisitRow::id).toList()).stream()
            .collect(Collectors.groupingBy(VisitMenuRow::visitId));
    Map<Long, List<PublicPersonRow>> people =
        mapper
            .findPeopleOfMedia(visits.stream().map(PublicVisitRow::mediaId).distinct().toList())
            .stream()
            .collect(Collectors.groupingBy(PublicPersonRow::ownerId));
    return visits.stream()
        .map(v ->
            new Visit(
                v,
                menus.getOrDefault(v.id(), List.of()),
                people.getOrDefault(v.mediaId(), List.of())))
        .toList();
  }

  private static ApiException notFound() {
    return new ApiException(ProblemCode.NOT_FOUND, "찾을 수 없습니다.");
  }
}
