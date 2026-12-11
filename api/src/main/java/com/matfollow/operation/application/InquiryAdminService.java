package com.matfollow.operation.application;

import com.matfollow.content.IntakeSubmissions;
import com.matfollow.operation.mail.MailQueue;
import com.matfollow.operation.persistence.InquiryMapper;
import com.matfollow.operation.persistence.InquiryRow;
import com.matfollow.operation.persistence.MailOutboxMapper;
import com.matfollow.operation.persistence.PublicDocumentMapper;
import com.matfollow.shared.audit.AuditTrail;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.security.AdminActor;
import com.matfollow.shared.web.Etags;
import com.matfollow.shared.web.PageTokens;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 운영자의 문의 처리(API 명세서 9.5, F-11·F-12, FR-ADMIN-20·21). 회신 이메일은 가려서 보이고, 원문 보기와 열람 내보내기는 사유와 함께 활동
 * 기록에 남긴다.
 */
@Service
@Transactional
public class InquiryAdminService {

  static final Set<String> STATUSES = Set.of("new", "in_progress", "done", "rejected");
  private static final Set<String> CLOSED = Set.of("done", "rejected");

  /** 처리 완료일부터 회신 이메일을 지울 때까지(POL-PRIV-04 확정값 5일). */
  static final int CLOSED_RETENTION_DAYS = 5;

  private static final String TABLE = "inquiries";

  private final InquiryMapper inquiries;
  private final MailOutboxMapper outbox;
  private final MailQueue mails;
  private final PublicDocumentMapper codes;
  private final IntakeSubmissions intake;
  private final AuditTrail audit;

  public InquiryAdminService(
      InquiryMapper inquiries,
      MailOutboxMapper outbox,
      MailQueue mails,
      PublicDocumentMapper codes,
      IntakeSubmissions intake,
      AuditTrail audit) {
    this.inquiries = inquiries;
    this.outbox = outbox;
    this.mails = mails;
    this.codes = codes;
    this.intake = intake;
    this.audit = audit;
  }

  public record InquiryPage(List<InquiryRow> items, String nextPageToken) {}

  /** 목록(최근부터). {@code overdue}면 처리 기한을 넘긴 열린 문의만. */
  @Transactional(readOnly = true)
  public InquiryPage list(
      @Nullable String status,
      @Nullable String typeCode,
      boolean overdue,
      @Nullable Integer pageSize,
      @Nullable String token) {
    String scope = "inquiries|" + status + "|" + typeCode + "|" + overdue;
    List<String> after = PageTokens.decode(token, scope);
    Long afterId = after == null ? null : parseId(after.getFirst());
    int size = PageTokens.pageSize(pageSize);
    LocalDate today = LocalDate.now(InquiryService.SEOUL);
    List<InquiryRow> rows =
        inquiries.findPage(status, typeCode, overdue ? today : null, afterId, size + 1);
    if (rows.size() <= size) {
      return new InquiryPage(rows, "");
    }
    List<InquiryRow> items = rows.subList(0, size);
    return new InquiryPage(
        items, PageTokens.encode(scope, List.of(Long.toString(items.getLast().id()))));
  }

  @Transactional(readOnly = true)
  public InquiryRow get(long id) {
    InquiryRow row = inquiries.find(id);
    if (row == null) {
      throw notFound();
    }
    return row;
  }

  public static String etag(InquiryRow row) {
    return Etags.of("inquiry", row.id(), row.updatedAt());
  }

  /**
   * 상태와 메모를 고친다. 바꾸지 않을 값은 null. 본인 확인 전 개인정보 요청은 완료로 바꿀 수 없다(422 {@code PRIVACY_NOT_VERIFIED}).
   * 개인정보 삭제 요청을 완료하면 그 이메일의 회신 주소와 보내지 않은 메일을 지운다(F-12 5단계).
   */
  public InquiryRow update(
      AdminActor actor,
      long id,
      @Nullable String ifMatch,
      @Nullable String status,
      boolean memoGiven,
      @Nullable String memo) {
    InquiryRow before = lock(id);
    Etags.requireMatch(ifMatch, etag(before));
    String nextStatus = status == null ? before.status() : status;
    String nextMemo = memoGiven ? memo : before.adminMemo();
    if ("done".equals(nextStatus) && before.privacyKind() != null && before.verifiedAt() == null) {
      throw new ApiException(
          ProblemCode.PRIVACY_NOT_VERIFIED, "요청자가 메일의 확인 링크로 본인 확인을 마친 뒤 완료할 수 있습니다.");
    }
    LocalDate purgeOn =
        CLOSED.contains(nextStatus)
            ? LocalDate.now(InquiryService.SEOUL).plusDays(CLOSED_RETENTION_DAYS)
            : before
                .createdAt()
                .atZone(InquiryService.SEOUL)
                .toLocalDate()
                .plusDays(InquiryService.OPEN_RETENTION_DAYS);
    inquiries.update(id, nextStatus, nextMemo, actor.userId(), purgeOn);
    if ("done".equals(nextStatus)
        && !"done".equals(before.status())
        && "deletion".equals(before.privacyKind())
        && before.replyEmail() != null) {
      outbox.deleteQueuedTo(before.replyEmail());
      inquiries.clearReplyEmail(before.replyEmail());
    }
    InquiryRow after = get(id);
    audit.record(
        actor,
        "edit",
        TABLE,
        id,
        null,
        AuditTrail.change(
            Map.of("status", before.status(), "adminMemo", String.valueOf(before.adminMemo())),
            Map.of("status", after.status(), "adminMemo", String.valueOf(after.adminMemo()))));
    return after;
  }

  /** 회신 메일을 발송함에 넣는다(POL-INQ-04). 회신 이메일이 없으면 422. */
  public void reply(AdminActor actor, long id, String text) {
    InquiryRow row = lock(id);
    if (row.replyEmail() == null) {
      throw new ApiException(ProblemCode.BUSINESS_RULE_VIOLATION, "회신 이메일이 없거나 이미 지운 문의입니다.");
    }
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("typeLabel", typeLabel(row.typeCode()));
    payload.put("reply", text);
    mails.enqueue("inquiry_reply", row.replyEmail(), payload);
    audit.record(actor, "reply", TABLE, id, null, Map.of("length", text.length()));
  }

  /** 회신 이메일 원문(사유와 함께 활동 기록 {@code view}). 없으면 null. */
  public @Nullable String revealEmail(AdminActor actor, long id, String reason) {
    InquiryRow row = get(id);
    audit.record(actor, "view", TABLE, id, reason, Map.of("field", "reply_email"));
    return row.replyEmail();
  }

  /**
   * 개인정보 열람 요청의 내보내기: 그 회신 이메일로 받은 문의 기록 모두. 본인 확인 전이면 422, 사유는 활동 기록 {@code export}에 남는다(F-12
   * 4단계).
   */
  public List<InquiryRow> export(AdminActor actor, long id, String reason) {
    InquiryRow row = get(id);
    if (row.privacyKind() == null) {
      throw new ApiException(ProblemCode.BUSINESS_RULE_VIOLATION, "개인정보 요청만 내보낼 수 있습니다.");
    }
    if (row.verifiedAt() == null) {
      throw new ApiException(ProblemCode.PRIVACY_NOT_VERIFIED, "본인 확인을 마친 뒤 내보낼 수 있습니다.");
    }
    if (row.replyEmail() == null) {
      throw new ApiException(ProblemCode.BUSINESS_RULE_VIOLATION, "회신 이메일을 이미 지운 요청입니다.");
    }
    List<InquiryRow> records = inquiries.findByEmail(row.replyEmail());
    audit.record(actor, "export", TABLE, id, reason, Map.of("count", records.size()));
    return records;
  }

  /** 영상 제보를 입력 대기열로 보낸다. 문의의 링크를 쓰고, 넣은 대기열 번호를 돌려준다. */
  public long toIntake(AdminActor actor, long id) {
    InquiryRow row = lock(id);
    if (!"video_submission".equals(row.typeCode()) || row.linkUrl() == null) {
      throw new ApiException(ProblemCode.BUSINESS_RULE_VIOLATION, "영상 링크가 있는 영상 제보만 보낼 수 있습니다.");
    }
    return intake.submitFromInquiry(actor, row.linkUrl(), id);
  }

  /** {@code s***@example.com}처럼 가린다. */
  public static @Nullable String mask(@Nullable String email) {
    if (email == null) {
      return null;
    }
    int at = email.indexOf('@');
    if (at <= 0) {
      return "***";
    }
    return email.charAt(0) + "***" + email.substring(at);
  }

  private String typeLabel(String typeCode) {
    return codes.findActiveCodes(InquiryService.INQUIRY_TYPE_GROUP, "ko").stream()
        .filter(code -> code.code().equals(typeCode))
        .map(PublicDocumentMapper.CodeRow::label)
        .findFirst()
        .orElse(typeCode);
  }

  private InquiryRow lock(long id) {
    InquiryRow row = inquiries.lock(id);
    if (row == null) {
      throw notFound();
    }
    return row;
  }

  private static long parseId(String value) {
    try {
      return Long.parseLong(value);
    } catch (NumberFormatException ex) {
      throw new ApiException(ProblemCode.INVALID_PAGE_TOKEN, "목록 토큰이 올바르지 않습니다.");
    }
  }

  private static ApiException notFound() {
    return new ApiException(ProblemCode.NOT_FOUND, "문의를 찾을 수 없습니다.");
  }
}
