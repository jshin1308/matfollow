package com.matfollow.content.web;

import com.matfollow.content.application.PublicCatalogService;
import com.matfollow.content.application.PublicCatalogService.Bbox;
import com.matfollow.content.persistence.PublicPlaceRow;
import com.matfollow.content.web.PublicViews.LngLat;
import com.matfollow.content.web.PublicViews.PlaceCard;
import com.matfollow.content.web.PublicViews.VisitView;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.web.ApiVersions;
import com.matfollow.shared.web.PublicCache;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.WebRequest;

/**
 * 공개 지도·가게·지역·검색·사이트맵 API(API 명세서 8.2, 결정 기록 0031). 로그인 없이 부르고 CDN이 캐시한다. 사용자 위치는 받지 않는다(가까운 순은
 * 기기에서 계산, FR-MAP-04, POL-LOC-01).
 */
@RestController
class PublicPlacesController {

  static final String GEO_JSON = "application/geo+json";

  private static final Set<String> SEARCH_TYPES = Set.of("place", "person", "channel");

  private final PublicCatalogService catalog;
  private final PublicCache cache;

  PublicPlacesController(PublicCatalogService catalog, PublicCache cache) {
    this.catalog = catalog;
    this.cache = cache;
  }

  // 지도 핀(GeoJSON, RFC 7946)

  record Point(
      @Schema(allowableValues = "Point") String type,
      @Schema(description = "[경도, 위도]") List<Double> coordinates) {}

  record PinProperties(
      String name,
      String slug,
      String address,
      @Schema(description = "open·closed·unknown. 폐업은 흐리게") String status,
      int visitCount,
      @Nullable String foodGroup) {}

  record Pin(
      @Schema(allowableValues = "Feature") String type,
      @Schema(description = "가게 공개 번호") String id,
      Point geometry,
      PinProperties properties) {}

  record PinCollection(
      @Schema(allowableValues = "FeatureCollection") String type,
      @Schema(description = "대표 순서(순위 제외 맨 뒤, 폐업 그 앞, 근거 수 → 최근 공개 순). 지도 아래 목록도 이 순서")
          List<Pin> features,
      @Schema(description = "1,000곳을 넘어 잘림. 확대하면 다시 부른다") boolean truncated) {}

  /** 지도 영역 안의 공개 가게(FR-MAP-01·03·04). 지도 아래 목록도 이 결과를 쓴다. */
  @GetMapping(
      path = "/map/pins",
      version = ApiVersions.V1,
      produces = {GEO_JSON, "application/json"})
  ResponseEntity<PinCollection> pins(
      @Parameter(description = "서경,남위,동경,북위(WGS84)", required = true) @RequestParam String bbox,
      @Parameter(description = "지도 확대 수준 0~22", required = true) @RequestParam int zoom,
      @Parameter(description = "출연자 공개 번호") @RequestParam(required = false)
          @Nullable String personId,
      @Parameter(description = "공통 코드 food_group") @RequestParam(required = false)
          @Nullable String foodGroup,
      @Parameter(description = "true면 지금 영업 중(가게 시간대 기준)") @RequestParam(defaultValue = "false")
          boolean openNow,
      WebRequest request) {
    Bbox box = bbox(bbox, zoom);
    var pins = catalog.pins(box, blankToNull(personId), blankToNull(foodGroup), openNow);
    var features =
        pins.places().stream()
            .map(p ->
                new Pin(
                    "Feature",
                    p.publicId(),
                    new Point("Point", List.of(p.longitude(), p.latitude())),
                    new PinProperties(
                        p.name(),
                        p.slug(),
                        p.address(),
                        p.status(),
                        p.visitCount(),
                        p.foodGroup())))
            .toList();
    return cache.respond(
        new PinCollection("FeatureCollection", features, pins.truncated()), request);
  }

  // 가게 상세

  record OpeningHour(
      @Schema(description = "ISO 요일 1=월 ~ 7=일") int weekday,
      @Schema(type = "string", example = "11:30") @Nullable LocalTime opensAt,
      @Schema(type = "string", example = "21:00") @Nullable LocalTime closesAt,
      boolean closesNextDay,
      boolean dayOff,
      @Nullable String memo) {}

  record PlaceLink(
      @Schema(description = "map·booking·delivery·official·sns") String kind,
      String service,
      String url) {}

  record PlacePage(
      String publicId,
      @Schema(description = "주소의 이름 부분. 다르면 화면이 바른 주소로 301") String slug,
      String name,
      String address,
      LngLat location,
      @Schema(description = "open·closed·unknown") String status,
      @Nullable LocalDate closedOn,
      @Nullable String foodGroup,
      @Nullable String adminArea,
      @Nullable String locality,
      @Nullable String sigunguCode,
      @Schema(description = "마지막 확인일. JSON-LD dateModified와 같은 값") @Nullable Instant verifiedAt,
      @Nullable LocalDate ownerChangedOn,
      @Schema(description = "영업시간 기준 시간대(IANA)") String timezone,
      List<OpeningHour> hours,
      List<PlaceLink> links,
      @Schema(description = "공개 근거(최근 영상부터)") List<VisitView> visits,
      @Schema(description = "폐업이면 근처 2km의 영업 중 근거 가게 최대 5곳") List<PlaceCard> nearbyPlaces,
      boolean indexable) {}

  @GetMapping(path = "/places/{publicId}", version = ApiVersions.V1)
  ResponseEntity<PlacePage> place(@PathVariable String publicId, WebRequest request) {
    var detail = catalog.place(publicId);
    PublicPlaceRow p = detail.place();
    var body =
        new PlacePage(
            p.publicId(),
            p.slug(),
            p.name(),
            p.address(),
            new LngLat(p.longitude(), p.latitude()),
            p.status(),
            p.closedOn(),
            p.foodGroup(),
            p.adminArea(),
            p.locality(),
            p.sigunguCode(),
            p.verifiedAt(),
            p.ownerChangedOn(),
            p.timezone(),
            detail.hours().stream()
                .map(h ->
                    new OpeningHour(
                        h.weekday(),
                        h.opensAt(),
                        h.closesAt(),
                        h.closesNextDay(),
                        h.dayOff(),
                        h.memo()))
                .toList(),
            detail.links().stream()
                .map(l -> new PlaceLink(l.kind(), l.service(), l.url()))
                .toList(),
            detail.visits().stream().map(v -> PublicViews.visit(v, p.ownerChangedOn())).toList(),
            detail.nearby().stream().map(PublicViews::card).toList(),
            p.indexable());
    return cache.respond(body, request);
  }

  // 지역

  record AreaPage(
      String sigunguCode,
      @Schema(description = "예: 서울특별시 마포구") String name,
      List<PlaceCard> places,
      boolean truncated,
      @Schema(description = "검색 노출 기준을 채운 가게가 5곳 이상(POL-DISP-05)") boolean indexable) {}

  @GetMapping(path = "/areas/{sigunguCode}", version = ApiVersions.V1)
  ResponseEntity<AreaPage> area(@PathVariable String sigunguCode, WebRequest request) {
    if (!sigunguCode.matches("^[0-9]{5}$")) {
      throw new ApiException(ProblemCode.NOT_FOUND, "찾을 수 없습니다.");
    }
    var area = catalog.area(sigunguCode);
    return cache.respond(
        new AreaPage(
            area.sigunguCode(),
            area.name(),
            area.places().stream().map(PublicViews::card).toList(),
            area.truncated(),
            area.indexable()),
        request);
  }

  // 검색

  record PersonHit(String publicId, String slug, String name) {}

  record ChannelHit(
      String name,
      @Nullable String handle,
      @Schema(description = "채널 주인 출연자의 공개 번호(출연자 페이지로)") @Nullable String personId) {}

  record SearchResult(List<PlaceCard> places, List<PersonHit> people, List<ChannelHit> channels) {}

  /** 상호·별칭·초성, 출연자, 채널 검색(FR-SEARCH-01·02). 종류별 최대 20건. */
  @GetMapping(path = "/search", version = ApiVersions.V1)
  ResponseEntity<SearchResult> search(
      @Parameter(description = "1~50자", required = true) @RequestParam String q,
      @Parameter(description = "place·person·channel(쉼표로 여러 개). 없으면 모두")
          @RequestParam(required = false)
          @Nullable String type,
      WebRequest request) {
    String query = q.strip();
    if (query.isEmpty() || query.length() > 50) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "q는 1~50자입니다.");
    }
    Set<String> types =
        type == null || type.isBlank()
            ? SEARCH_TYPES
            : Set.copyOf(Arrays.stream(type.split(",")).map(String::strip).toList());
    if (!SEARCH_TYPES.containsAll(types)) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "type은 place·person·channel입니다.");
    }
    var result =
        catalog.search(
            query, types.contains("place"), types.contains("person"), types.contains("channel"));
    return cache.respond(
        new SearchResult(
            result.places().stream().map(PublicViews::card).toList(),
            result.people().stream()
                .map(p -> new PersonHit(p.publicId(), p.slug(), p.name()))
                .toList(),
            result.channels().stream()
                .map(c -> new ChannelHit(c.name(), c.handle(), c.ownerPublicId()))
                .toList()),
        request);
  }

  // 사이트맵

  record SitemapEntry(
      @Schema(description = "place·person·media·area") String kind,
      @Schema(description = "공개 번호(지역은 시·군·구 코드)") String id,
      @Nullable String slug,
      @Nullable Instant lastModified) {}

  record SitemapEntries(List<SitemapEntry> items) {}

  /** 검색 노출 기준을 채운 가게·출연자·영상·지역(FR-SEO-03, POL-DISP-04·05). Nuxt가 sitemap.xml을 만든다. */
  @GetMapping(path = "/seo/sitemap-entries", version = ApiVersions.V1)
  ResponseEntity<SitemapEntries> sitemapEntries(WebRequest request) {
    return cache.respond(
        new SitemapEntries(
            catalog.sitemapEntries().stream()
                .map(e -> new SitemapEntry(e.kind(), e.id(), e.slug(), e.lastModified()))
                .toList()),
        request);
  }

  /** {@code 서,남,동,북}을 읽는다. 날짜 변경선을 넘거나 확대 수준에 비해 너무 넓으면 400(설계 문서 F-08). */
  static Bbox bbox(String value, int zoom) {
    if (zoom < 0 || zoom > 22) {
      throw invalid("zoom은 0~22입니다.");
    }
    String[] parts = value.split(",");
    if (parts.length != 4) {
      throw invalid("bbox는 서경,남위,동경,북위 네 수입니다.");
    }
    double[] v = new double[4];
    try {
      for (int i = 0; i < 4; i++) {
        v[i] = Double.parseDouble(parts[i].strip());
      }
    } catch (NumberFormatException ex) {
      throw invalid("bbox는 서경,남위,동경,북위 네 수입니다.");
    }
    var box = new Bbox(v[0], v[1], v[2], v[3]);
    if (box.west() < -180 || box.east() > 180 || box.south() < -90 || box.north() > 90) {
      throw invalid("bbox가 경도 -180~180, 위도 -90~90을 벗어났습니다.");
    }
    if (box.west() >= box.east() || box.south() >= box.north()) {
      throw invalid("bbox는 서 < 동, 남 < 북이어야 합니다.");
    }
    // 화면 너비 1,280px(타일 다섯 장)의 넉넉히 두 배까지. 이보다 넓으면 더 확대해서 부른다.
    double maxSpan = 360.0 / Math.pow(2, zoom) * 10;
    if (box.east() - box.west() > maxSpan || box.north() - box.south() > maxSpan) {
      throw invalid("확대 수준에 비해 영역이 너무 넓습니다.");
    }
    return box;
  }

  private static @Nullable String blankToNull(@Nullable String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }

  private static ApiException invalid(String detail) {
    return new ApiException(ProblemCode.VALIDATION_FAILED, detail);
  }
}
