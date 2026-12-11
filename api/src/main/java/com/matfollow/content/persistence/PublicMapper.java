package com.matfollow.content.persistence;

import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.jspecify.annotations.Nullable;

/**
 * 공개 화면 읽기(API 명세서 8.2·8.3, 결정 기록 0031). 가게·근거·노출 조치 표를 한 SQL로 읽는 읽기 전용 질의다. 쓰기는 하지 않는다. 모든 값은
 * {@code #{}}로 넘긴다(결정 기록 0003).
 */
@Mapper
public interface PublicMapper {

  /** 영역 안의 공개 가게를 대표 순서(순위 제외 맨 뒤, 폐업 그 앞, 근거 수 → 최근 공개)로. */
  List<PublicPlaceRow> findPins(
      double west,
      double south,
      double east,
      double north,
      @Nullable String personId,
      @Nullable String foodGroup,
      boolean openNow,
      int limit);

  List<PublicPlaceRow> findAreaPlaces(String sigunguCode, int limit);

  @Nullable PublicPlaceRow findPlace(String publicId);

  /** 폐업 가게 근처(2km)의 영업 중인 공개 가게. */
  List<PublicPlaceRow> findNearby(long placeId, int limit);

  List<PublicHourRow> findHours(long placeId);

  List<PublicLinkRow> findLinks(long placeId);

  /** 공개 근거. {@code placeId}나 {@code mediaId} 중 하나로 거른다. */
  List<PublicVisitRow> findVisits(@Nullable Long placeId, @Nullable Long mediaId);

  List<VisitMenuRow> findMenus(List<Long> visitIds);

  /** 콘텐츠별 출연자({@code ownerId}가 콘텐츠 번호). */
  List<PublicPersonRow> findPeopleOfMedia(List<Long> mediaIds);

  /** 공개 근거가 있는 콘텐츠. 지운 콘텐츠·제외한 콘텐츠는 없다. */
  @Nullable PublicMediaRow findMedia(String publicId);

  @Nullable String findMediaPublicIdByExternal(String platformCode, String externalId);

  /** 이 콘텐츠의 공개 근거가 있는 공개 가게. */
  List<PublicPlaceRow> findPlacesOfMedia(long mediaId);

  /** 숨기지 않은 출연자({@code ownerId}는 0). */
  @Nullable PublicPersonRow findPerson(String publicId);

  /** 출연자가 나오거나 출연자 본인 채널의 영상에 나온 공개 가게. */
  List<PublicPlaceRow> findPlacesOfPerson(long personId, int limit);

  /** 출연자 본인 채널과 고정 출연 프로그램의 채널. */
  List<PublicChannelRow> findChannelsOfPerson(long personId);

  List<PublicPlaceRow> searchPlaces(String key, int limit);

  List<PublicPersonRow> searchPeople(String key, int limit);

  List<PublicChannelRow> searchChannels(String key, int limit);

  /** 검색 노출 기준을 채운 가게·출연자·영상·지역(지역은 5곳 이상). */
  List<SitemapRow> findSitemapEntries(int areaMinimum);
}
