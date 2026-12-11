package com.matfollow.content.importing;

import com.matfollow.content.VideoLinks;
import com.matfollow.content.VideoLinks.VideoLink;
import com.matfollow.content.application.MediaAdminService;
import com.matfollow.content.application.MediaAdminService.MediaDetail;
import com.matfollow.content.application.MediaAdminService.MediaInput;
import com.matfollow.content.application.MediaAdminService.Menu;
import com.matfollow.content.application.MediaAdminService.VisitDetail;
import com.matfollow.content.importing.ImportFile.Column;
import com.matfollow.content.importing.ImportFile.Row;
import com.matfollow.content.persistence.ContentAdminMapper;
import com.matfollow.content.persistence.ImportRowResult;
import com.matfollow.content.persistence.ImportRunMapper;
import com.matfollow.content.persistence.ImportRunRow;
import com.matfollow.place.PlaceCatalog;
import com.matfollow.place.PlaceCatalog.ImportMatch;
import com.matfollow.shared.audit.AuditTrail;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.security.AdminActor;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 일괄 등록(FR-ADMIN-13, 결정 기록 0030). 파일을 읽어 진행 기록을 만들고 202로 바로 답한 뒤, 행마다 따로 트랜잭션을 열어 콘텐츠·근거 초안을 만든다.
 * 근거는 초안으로만 넣고 공개는 운영자가 체크리스트(원 채널 확인 포함)를 거쳐 한다(POL-CONT-11).
 */
@Service
public class ImportService {

  private static final Logger log = LoggerFactory.getLogger(ImportService.class);

  private static final Set<String> YES = Set.of("y", "yes", "예", "o", "true", "1", "광고");
  private static final Set<String> NO = Set.of("n", "no", "아니오", "x", "false", "0");

  private final ImportRunMapper runs;
  private final ContentAdminMapper content;
  private final MediaAdminService media;
  private final PlaceCatalog places;
  private final AuditTrail audit;
  private final TransactionTemplate tx;
  private final AsyncTaskExecutor executor;

  public ImportService(
      ImportRunMapper runs,
      ContentAdminMapper content,
      MediaAdminService media,
      PlaceCatalog places,
      AuditTrail audit,
      TransactionTemplate tx,
      // 예약 작업(@EnableScheduling)의 taskScheduler도 AsyncTaskExecutor라 Boot가 만든 일반 실행기를 이름으로 고른다.
      @Qualifier(TaskExecutionAutoConfiguration.APPLICATION_TASK_EXECUTOR_BEAN_NAME)
          AsyncTaskExecutor executor) {
    this.runs = runs;
    this.content = content;
    this.media = media;
    this.places = places;
    this.audit = audit;
    this.tx = tx;
    this.executor = executor;
  }

  public record ImportRun(ImportRunRow run, List<ImportRowResult> rows) {}

  /** 파일을 읽어 진행 기록을 만들고 처리를 뒤로 넘긴다. 파일 모양이 틀리면 400이고 기록을 만들지 않는다. */
  public ImportRun start(AdminActor actor, String fileName, byte[] bytes) {
    List<Row> rows = ImportFile.read(bytes);
    long id = runs.insertRun(fileName, rows.size(), actor.userId());
    audit.record(
        actor,
        "create",
        "import_runs",
        id,
        null,
        Map.of("fileName", fileName, "rows", rows.size()));
    executor.execute(() -> process(actor, id, rows));
    return get(id);
  }

  public ImportRun get(long id) {
    ImportRunRow run = runs.findRun(id);
    if (run == null) {
      throw new ApiException(ProblemCode.NOT_FOUND, "일괄 등록 기록을 찾을 수 없습니다.");
    }
    return new ImportRun(run, runs.findRows(id));
  }

  private void process(AdminActor actor, long runId, List<Row> rows) {
    try {
      for (Row row : rows) {
        ImportRowResult result = processRow(actor, row);
        tx.executeWithoutResult(status -> {
          runs.insertRow(runId, result);
          runs.countRow(runId, "failed".equals(result.status()));
        });
      }
      runs.finishRun(runId, "done");
    } catch (RuntimeException ex) {
      log.error("일괄 등록 {} 처리가 멈췄습니다.", runId, ex);
      runs.finishRun(runId, "failed");
    }
  }

  private ImportRowResult processRow(AdminActor actor, Row row) {
    try {
      return tx.execute(status -> register(actor, row));
    } catch (ApiException ex) {
      return failed(row, ex.getMessage());
    } catch (RuntimeException ex) {
      log.warn("일괄 등록 {}행을 처리하지 못했습니다.", row.rowNo(), ex);
      return failed(row, "처리하지 못했습니다. 화면에서 직접 넣어 주세요.");
    }
  }

  /** 한 행: 값 확인 → 채널·가게 찾기 → 콘텐츠(없으면 등록) → 근거 초안 → 장면 시각·메뉴. */
  private ImportRowResult register(AdminActor actor, Row row) {
    VideoLink link =
        VideoLinks.parse(row.get(Column.URL))
            .orElseThrow(() -> rowError("영상 주소를 읽을 수 없습니다(YouTube 영상 주소만)."));
    LocalDate publishedOn = date(required(row, Column.PUBLISHED_ON));
    Integer sceneSec = sceneSec(row.get(Column.SCENE));
    boolean sponsored = sponsored(row.get(Column.SPONSORED));
    List<Menu> menus = menus(row.get(Column.MENUS));
    long channelId = channel(required(row, Column.CHANNEL));

    ImportMatch match =
        places.matchForImport(
            actor, required(row, Column.PLACE_NAME), required(row, Column.ADDRESS));
    if (match.place() == null) {
      throw rowError(String.valueOf(match.problem()));
    }

    String existing = content.findMediaPublicIdByExternal(link.platformCode(), link.externalId());
    MediaDetail detail =
        existing != null
            ? media.get(existing)
            : media.create(
                actor,
                link.url(),
                new MediaInput(channelId, null, null, publishedOn, sponsored, null));
    String mediaId = detail.media().publicId();
    if (content.findActiveVisit(detail.media().id(), match.place().id()) != null) {
      return new ImportRowResult(row.rowNo(), "skipped", "이미 연결된 가게입니다.", mediaId, null);
    }
    VisitDetail visit = media.linkPlace(actor, mediaId, detail.etag(), match.place().publicId());
    if (sceneSec != null) {
      visit = media.updateVisit(actor, visit.visit().id(), visit.etag(), sceneSec, null, null);
    }
    if (!menus.isEmpty()) {
      visit = media.replaceMenus(actor, visit.visit().id(), visit.etag(), menus);
    }
    return new ImportRowResult(row.rowNo(), "created", null, mediaId, visit.visit().id());
  }

  private long channel(String value) {
    List<Long> ids = content.findActiveChannelIdsByNameOrHandle(value);
    if (ids.isEmpty()) {
      throw rowError("채널을 찾지 못했습니다. 채널을 먼저 등록해 주세요: " + value);
    }
    if (ids.size() > 1) {
      throw rowError("같은 이름의 채널이 여러 개입니다. 핸들(@...)로 적어 주세요.");
    }
    return ids.getFirst();
  }

  static LocalDate date(String value) {
    try {
      return LocalDate.parse(value.replace('.', '-').replace('/', '-'));
    } catch (DateTimeParseException ex) {
      throw rowError("게시일은 2026-11-01 형식으로 적어 주세요.");
    }
  }

  /** {@code 95}, {@code 1:35}, {@code 1:02:03}을 초로 바꾼다. */
  static @Nullable Integer sceneSec(@Nullable String value) {
    if (value == null) {
      return null;
    }
    if (!value.matches("^\\d{1,5}$|^\\d{1,2}:\\d{2}$|^\\d{1,2}:\\d{2}:\\d{2}$")) {
      throw rowError("장면 시각은 95, 1:35, 1:02:03처럼 적어 주세요.");
    }
    int seconds = 0;
    for (String part : value.split(":")) {
      seconds = seconds * 60 + Integer.parseInt(part);
    }
    return seconds;
  }

  static boolean sponsored(@Nullable String value) {
    if (value == null) {
      return false;
    }
    String key = value.toLowerCase(Locale.ROOT);
    if (YES.contains(key)) {
      return true;
    }
    if (NO.contains(key)) {
      return false;
    }
    throw rowError("광고 표시는 Y 또는 N으로 적어 주세요.");
  }

  /** 메뉴는 쉼표·빗금·가운뎃점으로 나눈다. */
  static List<Menu> menus(@Nullable String value) {
    if (value == null) {
      return List.of();
    }
    List<Menu> menus =
        Arrays.stream(value.split("[,/·]"))
            .map(String::strip)
            .filter(name -> !name.isEmpty())
            .map(name -> new Menu(name, null))
            .toList();
    if (menus.size() > 30 || menus.stream().anyMatch(m -> m.name().length() > 100)) {
      throw rowError("메뉴는 30개, 각 100자까지입니다.");
    }
    return menus;
  }

  private static String required(Row row, Column column) {
    String value = row.get(column);
    if (value == null) {
      throw rowError(column.header + " 칸이 비었습니다.");
    }
    return value;
  }

  private static ImportRowResult failed(Row row, @Nullable String message) {
    String text = message == null ? "처리하지 못했습니다." : message;
    return new ImportRowResult(
        row.rowNo(), "failed", text.length() > 300 ? text.substring(0, 300) : text, null, null);
  }

  private static ApiException rowError(String detail) {
    return new ApiException(ProblemCode.VALIDATION_FAILED, detail);
  }
}
