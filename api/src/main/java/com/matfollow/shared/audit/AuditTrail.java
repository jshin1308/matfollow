package com.matfollow.shared.audit;

import com.matfollow.shared.security.AdminActor;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * 운영자 활동 기록({@code app.admin_audit_logs}) 쓰기. 기록은 넣기만 하고 고치지 않는다(상세 설계서 F-16). 고친 기록은 {@code
 * detail}에 {@code {before, after}}를 담는다. 같은 트랜잭션에서 부르면 변경과 기록이 함께 남거나 함께 사라진다.
 */
@Component
public class AuditTrail {

  private final AdminAuditLogMapper mapper;
  private final JsonMapper json;

  public AuditTrail(AdminAuditLogMapper mapper, JsonMapper json) {
    this.mapper = mapper;
    this.json = json;
  }

  /** 상세 없이 남긴다. */
  public void record(AdminActor actor, String action, String table, Object targetId) {
    record(actor, action, table, targetId, null, null);
  }

  /**
   * 한 건을 남긴다.
   *
   * @param action {@code create}·{@code edit}·{@code delete}·{@code publish}·{@code skip} 등
   * @param table 대상 표 이름(스키마 없이)
   * @param targetId 대상 번호(공개 번호가 있으면 공개 번호)
   * @param reason 사유(내보내기 등에서 필수)
   * @param detail JSON으로 남길 상세
   */
  public void record(
      AdminActor actor,
      String action,
      String table,
      Object targetId,
      @Nullable String reason,
      @Nullable Map<String, ?> detail) {
    mapper.insert(
        new AdminAuditLogEntry(
            actor.userId(),
            action,
            table,
            String.valueOf(targetId),
            null,
            actor.clientIp().getHostAddress(),
            reason,
            detail == null ? null : json.writeValueAsString(detail)));
  }

  /** 고치기 전후 값({@code {before, after}}). */
  public static Map<String, @Nullable Object> change(
      @Nullable Object before, @Nullable Object after) {
    Map<String, @Nullable Object> detail = new LinkedHashMap<>();
    detail.put("before", before);
    detail.put("after", after);
    return detail;
  }
}
