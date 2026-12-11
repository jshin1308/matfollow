package com.matfollow.operation.persistence;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.jspecify.annotations.Nullable;

/** 공개 사이트 문서와 화면 선택지(API 명세서 8.1). 게시한 판과 활성 코드만 읽는다. */
@Mapper
public interface PublicDocumentMapper {

  record DocumentRow(
      String kind,
      String lang,
      int version,
      String body,
      Instant publishedAt,
      @Nullable LocalDate effectiveOn) {}

  record CodeRow(String code, @Nullable String parentCode, String label) {}

  /** 게시한 판 중 {@code version}(없으면 가장 최근 판). */
  @Nullable DocumentRow findPublished(String kind, String lang, @Nullable Integer version);

  /** 게시한 판 번호들(최근 판부터). */
  List<Integer> findPublishedVersions(String kind, String lang);

  List<CodeRow> findActiveCodes(String groupCode, String lang);
}
