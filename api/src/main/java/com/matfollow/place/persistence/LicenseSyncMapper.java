package com.matfollow.place.persistence;

import com.matfollow.place.application.LicenseRecord;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Mapper;
import org.jspecify.annotations.Nullable;

/** 인허가 동기화·연결 후보·정기 작업 기록(설계 문서 F-04·F-05). 모든 값은 {@code #{}}로 넘긴다(결정 기록 0003). */
@Mapper
public interface LicenseSyncMapper {

  /** 같은 작업이 6시간 안에 돌고 있지 않으면 새 실행 기록을 만들고 번호를 돌려준다. 돌고 있으면 null. */
  @Nullable Long startRun(String job, Instant startedAt);

  void finishRun(
      long id,
      String status,
      int insertedCount,
      int updatedCount,
      int closedCount,
      @Nullable String error);

  /** 작업의 마지막 성공 실행 시작 시각. */
  @Nullable Instant lastSuccessStartedAt(String job);

  /**
   * 원본 행을 관리번호로 넣거나 고친다. 원본 갱신 시점이 같으면 건너뛴다. 넣은 행·고친 행·이번에 폐업으로 바뀐 행의 수를 돌려준다. 좌표는 EPSG:5174에서
   * 4326으로 바꾼다.
   */
  UpsertCounts upsert(List<LicenseRecord> records, Instant syncedAt);

  /** 이번 실행에서 바뀐 인허가와 영업 여부가 다른 연결된 가게에 상태 이력을 넣는다. 넣은 수. */
  int recordStatusChanges(long runId, Instant syncedAt);

  /** 이번 실행에서 바뀐 인허가 중 직접 등록 가게와 상호 검색 키가 같고 50m 안인 것을 연결 후보로 넣는다. 넣은 수. */
  int createCandidates(Instant syncedAt);

  List<SyncRunRow> recentRuns(int limit);

  List<LicenseCandidateRow> pendingCandidates(int limit);

  @Nullable LicenseCandidateRow lockCandidate(long id);

  void decideCandidate(long id, String status, UUID decidedBy);

  /** 직접 등록 가게를 인허가와 잇는다. 그때부터 폐업이 자동 반영된다(FR-ADMIN-17). */
  int linkPlaceToLicense(long placeId, String mgmtNo, UUID updatedBy);

  record UpsertCounts(int inserted, int updated, int closed) {}
}
