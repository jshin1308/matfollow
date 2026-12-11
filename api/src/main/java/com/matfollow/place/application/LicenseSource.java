package com.matfollow.place.application;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** 인허가 원본(공공데이터포털). 시험은 가짜를 넣는다. */
public interface LicenseSource {

  /**
   * 업종 {@code serviceCode}의 {@code pageNo}쪽(1부터)을 받는다. {@code changedSince}가 있으면 그 시점 뒤에 갱신된 행만,
   * 없으면 폐업을 포함한 전체.
   */
  Page fetch(String serviceCode, @Nullable Instant changedSince, int pageNo);

  /**
   * @param records 다듬은 행
   * @param skipped 관리번호·상호가 없거나 형식이 틀려 버린 행 수
   * @param totalCount 원본이 알린 전체 행 수
   */
  record Page(List<LicenseRecord> records, int skipped, long totalCount) {}
}
