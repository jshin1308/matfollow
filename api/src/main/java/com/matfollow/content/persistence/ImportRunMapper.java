package com.matfollow.content.persistence;

import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Mapper;
import org.jspecify.annotations.Nullable;

/** 일괄 등록 진행 상태(FR-ADMIN-13). 모든 값은 {@code #{}}로 넘긴다(결정 기록 0003). */
@Mapper
public interface ImportRunMapper {

  long insertRun(String fileName, int totalRows, UUID createdBy);

  /** 한 행의 결과를 넣고 진행 수를 늘린다. */
  int insertRow(long runId, ImportRowResult row);

  int countRow(long runId, boolean failed);

  int finishRun(long runId, String status);

  @Nullable ImportRunRow findRun(long id);

  List<ImportRowResult> findRows(long runId);
}
