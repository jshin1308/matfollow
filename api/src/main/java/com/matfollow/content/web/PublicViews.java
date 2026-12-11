package com.matfollow.content.web;

import com.matfollow.content.application.PublicCatalogService.Visit;
import com.matfollow.content.persistence.PublicPersonRow;
import com.matfollow.content.persistence.PublicPlaceRow;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** 공개 API 응답 조각(가게 카드, 근거). 여러 공개 API가 같은 모양을 쓴다. */
final class PublicViews {

  private PublicViews() {}

  record LngLat(double longitude, double latitude) {}

  /** 목록·검색·영상·출연자 페이지의 가게 한 곳. */
  record PlaceCard(
      String publicId,
      String slug,
      String name,
      String address,
      LngLat location,
      @Schema(description = "open·closed·unknown") String status,
      @Schema(description = "공개 근거 수") int visitCount,
      @Schema(description = "공통 코드 food_group") @Nullable String foodGroup,
      @Schema(description = "검색 노출 기준을 채움. false면 화면이 noindex") boolean indexable) {}

  record PersonName(
      @Schema(description = "출연자 페이지가 없으면(숨김) null") @Nullable String publicId,
      @Nullable String slug,
      String name) {}

  record MediaRef(
      String publicId,
      String platformCode,
      @Nullable String externalId,
      String url,
      @Nullable String title,
      LocalDate publishedOn,
      @Schema(description = "광고 표시(POL-CONT-03)") boolean sponsored,
      @Schema(description = "ok·private·removed·platform_ended. ok가 아니면 화면이 플레이어 대신 안내")
          String linkStatus) {}

  record ChannelRef(String name, @Nullable String handle) {}

  record MenuName(String name, @Nullable String sizeCode) {}

  /** 공개 근거 한 건(FR-PLACE-02~04). */
  record VisitView(
      MediaRef media,
      ChannelRef channel,
      @Schema(description = "이름만(사진 없음)") List<PersonName> people,
      @Schema(description = "가게가 나오는 장면(초). 플레이어가 여기서 시작") @Nullable Integer sceneSec,
      @Schema(description = "운영자가 쓴 한 줄 요약") @Nullable String summary,
      List<MenuName> menus,
      @Schema(description = "업주가 바뀌기 전 영상") boolean beforeOwnerChange) {}

  static PlaceCard card(PublicPlaceRow row) {
    return new PlaceCard(
        row.publicId(),
        row.slug(),
        row.name(),
        row.address(),
        new LngLat(row.longitude(), row.latitude()),
        row.status(),
        row.visitCount(),
        row.foodGroup(),
        row.indexable());
  }

  static PersonName person(PublicPersonRow row) {
    boolean linkable = !"hidden".equals(row.visibility());
    return new PersonName(
        linkable ? row.publicId() : null, linkable ? row.slug() : null, row.name());
  }

  static VisitView visit(Visit detail, @Nullable LocalDate ownerChangedOn) {
    var v = detail.visit();
    return new VisitView(
        new MediaRef(
            v.mediaPublicId(),
            v.platformCode(),
            v.externalId(),
            v.url(),
            v.title(),
            v.publishedOn(),
            v.sponsored(),
            v.linkStatus()),
        new ChannelRef(v.channelName(), v.channelHandle()),
        detail.people().stream().map(PublicViews::person).toList(),
        v.sceneSec(),
        v.summary(),
        detail.menus().stream().map(m -> new MenuName(m.name(), m.sizeCode())).toList(),
        ownerChangedOn != null && v.publishedOn().isBefore(ownerChangedOn));
  }
}
