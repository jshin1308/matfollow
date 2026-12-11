package com.matfollow.place.application;

import com.matfollow.place.LicenseSyncFailed;
import com.matfollow.place.persistence.LicenseSyncMapper;
import com.matfollow.place.persistence.LicenseSyncMapper.UpsertCounts;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 인허가 동기화(설계 문서 F-05, FR-DATA-01~04). 첫 실행은 폐업을 포함한 전체를, 그 뒤로는 지난 성공 실행 이후 바뀐 행만 받아 관리번호로 넣거나 고친다.
 * 연결된 가게의 영업 여부가 바뀌면 상태 이력을 넣고(트리거가 가게 상태를 맞춤), 직접 등록 가게와 같은 곳으로 보이는 새 인허가는 연결 후보로 둔다. 쪽마다 트랜잭션을 나눠
 * 중간에 실패해도 받은 쪽은 남고, 다시 돌리면 같은 행은 건너뛴다.
 */
public class LicenseSyncService {

  public static final String JOB = "license";
  static final List<String> SERVICE_CODES =
      List.of("general_restaurant", "rest_restaurant", "bakery");
  private static final Logger log = LoggerFactory.getLogger(LicenseSyncService.class);
  private static final int ERROR_MAX = 1000;

  private final LicenseSource source;
  private final LicenseSyncMapper mapper;
  private final LicenseProperties properties;
  private final TransactionTemplate transactions;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  public LicenseSyncService(
      LicenseSource source,
      LicenseSyncMapper mapper,
      LicenseProperties properties,
      TransactionTemplate transactions,
      ApplicationEventPublisher events,
      Clock clock) {
    this.source = source;
    this.mapper = mapper;
    this.properties = properties;
    this.transactions = transactions;
    this.events = events;
    this.clock = clock;
  }

  /** 실행 결과. */
  public record Result(long runId, String status, int inserted, int updated, int closed) {}

  /** 실행 기록을 만든다. 이미 돌고 있으면 null. */
  public @Nullable Long start() {
    return mapper.startRun(JOB, clock.instant().truncatedTo(ChronoUnit.MICROS));
  }

  /** {@link #start()}로 만든 실행을 끝까지 돌린다. 실패해도 예외를 던지지 않고 기록과 알림을 남긴다. */
  public Result run(long runId) {
    Instant syncedAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
    Instant lastSuccess = mapper.lastSuccessStartedAt(JOB);
    Instant since = lastSuccess == null ? null : lastSuccess.minus(properties.overlap());
    int inserted = 0;
    int updated = 0;
    int closed = 0;
    try {
      for (String serviceCode : SERVICE_CODES) {
        int pageNo = 1;
        long seen = 0;
        while (true) {
          LicenseSource.Page page = source.fetch(serviceCode, since, pageNo);
          seen += page.records().size() + page.skipped();
          UpsertCounts counts = write(page.records(), syncedAt);
          inserted += counts.inserted();
          updated += counts.updated();
          closed += counts.closed();
          if ((page.records().isEmpty() && page.skipped() == 0) || seen >= page.totalCount()) {
            break;
          }
          pageNo++;
        }
      }
      int statusEvents =
          transactions.execute(tx -> {
            int changed = mapper.recordStatusChanges(runId, syncedAt);
            mapper.createCandidates(syncedAt);
            return changed;
          });
      mapper.finishRun(runId, "ok", inserted, updated, closed, null);
      log.info(
          "인허가 동기화를 마쳤습니다: 넣음 {}, 고침 {}, 폐업 {}, 가게 상태 이력 {}",
          inserted,
          updated,
          closed,
          statusEvents);
      return new Result(runId, "ok", inserted, updated, closed);
    } catch (RuntimeException e) {
      String error = summary(e);
      mapper.finishRun(runId, "failed", inserted, updated, closed, error);
      log.error("인허가 동기화가 실패했습니다: {}", error, e);
      events.publishEvent(new LicenseSyncFailed(runId, JOB, syncedAt, error));
      return new Result(runId, "failed", inserted, updated, closed);
    }
  }

  private UpsertCounts write(List<LicenseRecord> records, Instant syncedAt) {
    if (records.isEmpty()) {
      return new UpsertCounts(0, 0, 0);
    }
    // 한 쪽에 같은 관리번호가 두 번 오면 ON CONFLICT가 같은 행을 두 번 고칠 수 없으므로 뒤의 것만 쓴다.
    Map<String, LicenseRecord> unique = new LinkedHashMap<>();
    records.forEach(record -> unique.put(record.mgmtNo(), record));
    return transactions.execute(tx -> mapper.upsert(List.copyOf(unique.values()), syncedAt));
  }

  /** 개인정보가 없는 오류 요약(인증키가 주소에 섞여 나오지 않게 지운다). */
  private String summary(Exception e) {
    String message = e.getClass().getSimpleName() + ": " + String.valueOf(e.getMessage());
    String key = properties.serviceKey();
    if (key != null && !key.isBlank()) {
      message = message.replace(key, "***");
    }
    message = message.replaceAll("serviceKey=[^&\\s]+", "serviceKey=***");
    return message.length() > ERROR_MAX ? message.substring(0, ERROR_MAX) : message;
  }
}
