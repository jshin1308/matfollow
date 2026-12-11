package com.matfollow.content.web;

import com.matfollow.content.application.PublicCatalogService;
import com.matfollow.content.application.PublicCatalogService.MediaDetail;
import com.matfollow.content.web.PublicViews.ChannelRef;
import com.matfollow.content.web.PublicViews.MediaRef;
import com.matfollow.content.web.PublicViews.PersonName;
import com.matfollow.content.web.PublicViews.PlaceCard;
import com.matfollow.content.web.PublicViews.VisitView;
import com.matfollow.shared.web.ApiVersions;
import com.matfollow.shared.web.PublicCache;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.WebRequest;

/** 공개 영상·출연자 API(API 명세서 8.3, 결정 기록 0031). */
@RestController
class PublicMediaController {

  private final PublicCatalogService catalog;
  private final PublicCache cache;

  PublicMediaController(PublicCatalogService catalog, PublicCache cache) {
    this.catalog = catalog;
    this.cache = cache;
  }

  /** 이 영상 속 맛집. 가게마다 그 영상의 근거(장면 시각·요약·메뉴)를 함께 준다. */
  record MediaPlace(PlaceCard place, VisitView visit) {}

  record MediaPage(
      MediaRef media,
      ChannelRef channel,
      @Nullable String programName,
      List<PersonName> people,
      List<MediaPlace> places) {}

  @GetMapping(path = "/media/{publicId}", version = ApiVersions.V1)
  ResponseEntity<MediaPage> media(@PathVariable String publicId, WebRequest request) {
    return cache.respond(view(catalog.media(publicId)), request);
  }

  /** 영상 주소로 찾기(F-01·F-09). 해석할 수 없으면 400 {@code UNSUPPORTED_URL}, 등록되지 않았거나 공개 근거가 없으면 404. */
  @GetMapping(path = "/media:lookup", version = ApiVersions.V1)
  ResponseEntity<MediaPage> lookup(
      @Parameter(description = "영상 주소", required = true) @RequestParam String url,
      WebRequest request) {
    return cache.respond(view(catalog.lookup(url.strip())), request);
  }

  record PersonChannel(
      String name,
      @Nullable String handle,
      @Schema(description = "고정 출연 프로그램이면 그 이름, 본인 채널이면 null") @Nullable String programName) {}

  record PersonPage(
      String publicId,
      String slug,
      String name,
      List<PersonChannel> channels,
      @Schema(description = "다녀간 가게(대표 순서)") List<PlaceCard> places,
      @Schema(description = "검색 노출 기준(POL-DISP-05)과 권리자 요청(POL-NAME-07)") boolean indexable) {}

  /** 출연자 페이지(이름, 채널·프로그램, 다녀간 가게). 사진은 없다(POL-NAME-04). */
  @GetMapping(path = "/people/{publicId}", version = ApiVersions.V1)
  ResponseEntity<PersonPage> person(@PathVariable String publicId, WebRequest request) {
    var detail = catalog.person(publicId);
    var p = detail.person();
    return cache.respond(
        new PersonPage(
            p.publicId(),
            p.slug(),
            p.name(),
            detail.channels().stream()
                .map(c -> new PersonChannel(c.name(), c.handle(), c.programName()))
                .toList(),
            detail.places().stream().map(PublicViews::card).toList(),
            detail.indexable()),
        request);
  }

  private static MediaPage view(MediaDetail detail) {
    var m = detail.media();
    var visits = detail.visits();
    List<MediaPlace> places =
        detail.places().stream()
            .map(place ->
                new MediaPlace(
                    PublicViews.card(place),
                    PublicViews.visit(
                        visits.stream()
                            .filter(v -> v.visit().placeId() == place.id())
                            .findFirst()
                            .orElseThrow(),
                        place.ownerChangedOn())))
            .toList();
    return new MediaPage(
        new MediaRef(
            m.publicId(),
            m.platformCode(),
            m.externalId(),
            m.url(),
            m.title(),
            m.publishedOn(),
            m.sponsored(),
            m.linkStatus()),
        new ChannelRef(m.channelName(), m.channelHandle()),
        m.programName(),
        detail.people().stream().map(PublicViews::person).toList(),
        places);
  }
}
