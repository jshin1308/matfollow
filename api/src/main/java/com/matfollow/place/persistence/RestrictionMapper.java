package com.matfollow.place.persistence;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Mapper;
import org.jspecify.annotations.Nullable;

/** 노출 조치(설계 문서 F-06). 모든 값은 {@code #{}}로 넘긴다(결정 기록 0003). */
@Mapper
public interface RestrictionMapper {

  List<RestrictionRow> findByPlace(long placeId);

  @Nullable RestrictionRow lock(long id);

  /** 조치 사유 코드와 한국어 이름(운영 코드라 공개 공통 코드 API로는 내보내지 않는다). */
  record Reason(String code, String label) {}

  List<Reason> activeReasons();

  boolean activeReasonCode(String code);

  long insert(
      long placeId,
      String kind,
      String reasonCode,
      @Nullable Long inquiryId,
      Instant startsAt,
      @Nullable Instant endsAt,
      UUID approvedBy);

  void end(long id, Instant endsAt, UUID endedBy);
}
