package com.matfollow.content.persistence;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Mapper;
import org.jspecify.annotations.Nullable;

/** 관리자 콘텐츠 입력(API 명세서 9.3). 모든 값은 {@code #{}}로 넘긴다(결정 기록 0003). */
@Mapper
public interface ContentAdminMapper {

  // 출연자

  List<PersonRow> searchPeople(
      @Nullable String query, boolean deleted, @Nullable Long afterId, int limit);

  @Nullable PersonRow findPerson(String publicId);

  @Nullable PersonRow lockPerson(String publicId);

  long insertPerson(String publicId, String slug, String name, UUID createdBy);

  int updatePerson(long id, String slug, String name, UUID updatedBy);

  int markPersonDeleted(long id, UUID updatedBy);

  // 채널

  List<ChannelRow> searchChannels(@Nullable String query, @Nullable Long afterId, int limit);

  /** 이름이 같거나 핸들({@code @} 있든 없든)이 같은 지우지 않은 채널 번호(최대 3개). 일괄 등록이 쓴다. */
  List<Long> findActiveChannelIdsByNameOrHandle(String value);

  @Nullable ChannelRow findChannel(long id);

  @Nullable ChannelRow lockChannel(long id);

  long insertChannel(
      String platformCode,
      @Nullable String externalId,
      @Nullable String handle,
      String name,
      @Nullable Long ownerPersonId,
      UUID createdBy);

  int updateChannel(
      long id,
      @Nullable String externalId,
      @Nullable String handle,
      String name,
      @Nullable Long ownerPersonId,
      UUID updatedBy);

  int markChannelDeleted(long id, UUID updatedBy);

  boolean channelExternalIdTaken(String platformCode, String externalId, long exceptId);

  // 프로그램

  List<ProgramRow> findPrograms(@Nullable Long channelId);

  @Nullable ProgramRow findProgram(long id);

  @Nullable ProgramRow lockProgram(long id);

  long insertProgram(long channelId, String name, UUID createdBy);

  int updateProgram(long id, String name, UUID updatedBy);

  int markProgramDeleted(long id, UUID updatedBy);

  int touchProgram(long id, UUID updatedBy);

  List<PersonRefRow> findProgramHosts(List<Long> programIds);

  void deleteProgramHosts(long programId);

  void insertProgramHost(long programId, long personId, UUID createdBy);

  // 콘텐츠

  List<MediaRow> searchMedia(
      @Nullable String status,
      @Nullable Long channelId,
      @Nullable String query,
      @Nullable Long afterId,
      int limit);

  long countMedia(@Nullable String status, @Nullable Long channelId, @Nullable String query);

  @Nullable MediaRow findMedia(String publicId);

  @Nullable MediaRow lockMedia(String publicId);

  @Nullable String findMediaPublicIdByExternal(String platformCode, String externalId);

  long insertMedia(MediaInsert media);

  int updateMedia(
      long id,
      long channelId,
      @Nullable Long programId,
      @Nullable String title,
      LocalDate publishedOn,
      boolean sponsored,
      @Nullable String sponsorNote,
      UUID updatedBy);

  int updateMediaStatus(
      long id,
      String status,
      @Nullable String skipReason,
      @Nullable String skipNote,
      UUID updatedBy);

  int touchMedia(long id, UUID updatedBy);

  List<PersonRefRow> findMediaPeople(long mediaItemId);

  void deleteMediaPeople(long mediaItemId);

  void insertMediaPerson(long mediaItemId, long personId, String role, UUID createdBy);

  // 근거

  List<VisitRow> findVisitsOfMedia(long mediaItemId);

  @Nullable VisitRow findVisit(long id);

  @Nullable VisitRow lockVisit(long id);

  @Nullable VisitRow findActiveVisit(long mediaItemId, long placeId);

  long insertVisit(long placeId, long mediaItemId, UUID createdBy);

  int updateVisit(
      long id,
      @Nullable Integer sceneSec,
      @Nullable String summary,
      @Nullable String note,
      UUID updatedBy);

  int updateVisitStatus(long id, String status, @Nullable String skipReason, UUID updatedBy);

  int touchVisit(long id, UUID updatedBy);

  List<VisitMenuRow> findMenus(List<Long> visitIds);

  void deleteMenus(long visitId);

  void insertMenu(
      long visitId, String name, @Nullable String sizeCode, int sortOrder, UUID createdBy);

  /** 공통 코드가 활성인지. */
  boolean isActiveCode(String groupCode, String code);

  // 입력 대기열

  List<IntakeRow> findIntake(@Nullable String status, @Nullable Long afterId, int limit);

  @Nullable IntakeRow findIntakeItem(long id);

  @Nullable IntakeRow lockIntakeItem(long id);

  @Nullable IntakeRow findOpenIntake(String platformCode, String externalId);

  long insertIntake(
      String url,
      String platformCode,
      String externalId,
      UUID submittedBy,
      @Nullable Long inquiryId);

  int claimIntake(long id, UUID claimedBy);

  int releaseIntake(long id);

  int updateIntakeStatus(long id, String status);

  /** 입력을 시작한 대기열 항목에 콘텐츠를 잇는다(같은 영상의 대기·입력 중 항목). */
  int attachIntakeToMedia(String platformCode, String externalId, long mediaItemId);

  /** 콘텐츠 입력이 끝나면 이어진 대기열 항목을 끝낸다. */
  int finishIntakeOfMedia(long mediaItemId, String status);
}
