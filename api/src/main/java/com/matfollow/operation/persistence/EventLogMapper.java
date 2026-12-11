package com.matfollow.operation.persistence;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.jspecify.annotations.Nullable;

/** 행동 로그({@code app.event_logs}). 한 요청의 묶음을 INSERT 한 번으로 넣는다(F-18). */
@Mapper
public interface EventLogMapper {

  /** 넣을 한 줄. {@code placePublicId}는 가게 번호로 바꿔 넣고, 없는 가게면 비운다. */
  record EventLine(
      String type,
      Instant occurredAt,
      @Nullable String placePublicId,
      @Nullable String entry,
      @Nullable String propsJson) {}

  int insertAll(
      @Param("anonId") @Nullable UUID anonId,
      @Param("device") @Nullable String device,
      @Param("events") List<EventLine> events);
}
