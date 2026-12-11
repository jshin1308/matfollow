package com.matfollow.operation.application;

import com.matfollow.operation.persistence.MailOutboxMapper;
import com.matfollow.operation.persistence.MailOutboxRow;
import com.matfollow.shared.audit.AuditTrail;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.security.AdminActor;
import com.matfollow.shared.web.PageTokens;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 메일 발송 상태 보기와 실패한 메일 다시 보내기(API 명세서 9.6, F-13). */
@Service
@Transactional
public class MailOutboxService {

  private final MailOutboxMapper outbox;
  private final AuditTrail audit;

  public MailOutboxService(MailOutboxMapper outbox, AuditTrail audit) {
    this.outbox = outbox;
    this.audit = audit;
  }

  public record MailPage(List<MailOutboxRow> items, String nextPageToken) {}

  @Transactional(readOnly = true)
  public MailPage list(
      @Nullable String status, @Nullable Integer pageSize, @Nullable String token) {
    String scope = "mail|" + status;
    List<String> after = PageTokens.decode(token, scope);
    Long afterId;
    try {
      afterId = after == null ? null : Long.parseLong(after.getFirst());
    } catch (NumberFormatException ex) {
      throw new ApiException(ProblemCode.INVALID_PAGE_TOKEN, "목록 토큰이 올바르지 않습니다.");
    }
    int size = PageTokens.pageSize(pageSize);
    List<MailOutboxRow> rows = outbox.findPage(status, afterId, size + 1);
    if (rows.size() <= size) {
      return new MailPage(rows, "");
    }
    List<MailOutboxRow> items = rows.subList(0, size);
    return new MailPage(
        items, PageTokens.encode(scope, List.of(Long.toString(items.getLast().id()))));
  }

  /** 실패한 메일을 다시 대기로 돌린다. 실패 상태가 아니면 409 {@code STATE_CONFLICT}. */
  public MailOutboxRow retry(AdminActor actor, long id) {
    if (outbox.find(id) == null) {
      throw new ApiException(ProblemCode.NOT_FOUND, "메일을 찾을 수 없습니다.");
    }
    if (outbox.retry(id) == 0) {
      throw new ApiException(ProblemCode.STATE_CONFLICT, "실패한 메일만 다시 보낼 수 있습니다.");
    }
    audit.record(actor, "retry", "mail_outbox", id);
    return outbox.find(id);
  }
}
