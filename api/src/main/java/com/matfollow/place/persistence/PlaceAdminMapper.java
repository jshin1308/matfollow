package com.matfollow.place.persistence;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Mapper;
import org.jspecify.annotations.Nullable;

/** 관리자 가게 관리(API 명세서 9.4). 모든 값은 {@code #{}}로 넘긴다(결정 기록 0003). */
@Mapper
public interface PlaceAdminMapper {

  /**
   * 가게 검색. {@code key}는 {@code app.search_key}로 만든 검색 키(띄어쓰기·기호 무시), 비었으면 전체. 초성만 넣으면 초성 열과 맞춘다. 번호
   * 내림차순 키셋 쪽 나누기({@code afterId} 다음부터).
   */
  List<PlaceListRow> search(
      @Nullable String key,
      @Nullable String status,
      boolean deleted,
      @Nullable Long afterId,
      int limit);

  long count(@Nullable String key, @Nullable String status, boolean deleted);

  @Nullable PlaceRow findByPublicId(String publicId);

  @Nullable PlaceRow lockByPublicId(String publicId);

  @Nullable String findActivePublicIdByLicense(String mgmtNo);

  long insertPlace(PlaceInsert place);

  int updatePlace(PlaceUpdate place);

  int touch(long id, UUID updatedBy);

  int markDeleted(long id, UUID updatedBy);

  List<PlaceHourRow> findHours(long placeId);

  void deleteHours(long placeId);

  void insertHour(long placeId, PlaceHourRow hour, UUID createdBy);

  List<PlaceLinkRow> findLinks(long placeId);

  void deleteLinks(long placeId);

  void insertLink(long placeId, PlaceLinkRow link, UUID createdBy);

  List<PlaceNameRow> findNames(long placeId);

  void deleteNames(long placeId);

  void insertName(long placeId, PlaceNameRow name, UUID createdBy);

  List<PlaceStatusEventRow> findStatusEvents(long placeId);

  void insertStatusEvent(
      long placeId,
      String status,
      String source,
      LocalDate observedOn,
      @Nullable String evidence,
      @Nullable UUID createdBy);

  @Nullable LicensePlaceRow findLicensePlace(String mgmtNo);

  /** 인허가 검색: 상호 검색 키가 들어간 행을 영업 중 먼저, 이름 길이 순으로. */
  List<LicensePlaceRow> searchLicensePlaces(String key, @Nullable Boolean open, int limit);

  /** 직접 등록 전 중복 확인: 같은 검색 키의 인허가 식당 중 좌표가 {@code meters} 안인 것. */
  List<LicensePlaceRow> findNearbyLicenseDuplicates(
      String key, double longitude, double latitude, int meters);

  /** 상호의 검색 글자가 같고 주소(공백 뺀 글자)에 {@code addressKey}가 든 가게의 공개 번호(최대 3개). */
  List<String> findActiveByNameAndAddress(String name, String addressKey);

  /** 상호의 검색 글자가 같고 도로명·지번 주소에 {@code addressKey}가 든 영업 중 인허가 관리번호(최대 3개). */
  List<String> findOpenLicenseByNameAndAddress(String name, String addressKey);
}
