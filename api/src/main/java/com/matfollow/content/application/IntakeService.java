package com.matfollow.content.application;

import com.matfollow.content.IntakeSubmissions;
import com.matfollow.content.VideoLinks.VideoLink;
import com.matfollow.content.persistence.ContentAdminMapper;
import com.matfollow.content.persistence.IntakeRow;
import com.matfollow.shared.audit.AuditTrail;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.security.AdminActor;
import com.matfollow.shared.web.PageTokens;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 입력 대기열(FR-ADMIN-04·05). 운영자가 휴대폰에서 공유·붙여넣기로 영상 링크를 모으고, 입력할 때 "입력 중"으로 잡는다. 잡은 지 30분이 지나면 다른 운영자가
 * 잡을 수 있다. 같은 영상은 대기·입력 중에 하나만 둔다.
 */
@Service
@Transactional
public class IntakeService implements IntakeSubmissions {

  private final ContentAdminMapper content;
  private final AuditTrail audit;

  public IntakeService(ContentAdminMapper content, AuditTrail audit) {
    this.content = content;
    this.audit = audit;
  }

  public record IntakePage(List<IntakeRow> items, String nextPageToken) {}

  @Transactional(readOnly = true)
  public IntakePage list(
      @Nullable String status, @Nullable Integer pageSize, @Nullable String token) {
    String scope = "intake|" + status;
    Long after = CatalogAdminService.afterId(PageTokens.decode(token, scope));
    int size = PageTokens.pageSize(pageSize);
    List<IntakeRow> rows = content.findIntake(status, after, size + 1);
    var page = CatalogAdminService.page(rows, size, scope, IntakeRow::id);
    return new IntakePage(page.items(), page.nextPageToken());
  }

  /** 링크를 넣는다. 이미 대기 중이거나 등록된 영상이면 409 {@code ALREADY_EXISTS}(설명에 그 항목·콘텐츠). */
  public IntakeRow add(AdminActor actor, String url) {
    return item(insert(actor, url, null));
  }

  /** 영상 제보 문의를 대기열에 넣는다(API 명세서 9.5 {@code :to-intake}). 대기열 항목에 문의 번호를 남긴다. */
  @Override
  public long submitFromInquiry(AdminActor actor, String url, long inquiryId) {
    return insert(actor, url, inquiryId);
  }

  private long insert(AdminActor actor, String url, @Nullable Long inquiryId) {
    VideoLink link = MediaAdminService.parse(url);
    IntakeRow open = content.findOpenIntake(link.platformCode(), link.externalId());
    if (open != null) {
      throw new ApiException(ProblemCode.ALREADY_EXISTS, "이미 대기열에 있습니다: " + open.id());
    }
    String media = content.findMediaPublicIdByExternal(link.platformCode(), link.externalId());
    if (media != null) {
      throw MediaAdminService.mediaExists(media);
    }
    long id =
        content.insertIntake(
            link.url(), link.platformCode(), link.externalId(), actor.userId(), inquiryId);
    audit.record(actor, "create", "intake_queue", id, null, Map.of("url", link.url()));
    return id;
  }

  /** 입력을 시작한다. 다른 운영자가 30분 안에 잡았으면 409 {@code STATE_CONFLICT}. */
  public IntakeRow claim(AdminActor actor, long id) {
    IntakeRow item = lockOpen(id);
    if (item.claimedBy() != null && !item.claimedBy().equals(actor.userId())) {
      throw new ApiException(
          ProblemCode.INTAKE_ALREADY_CLAIMED,
          (item.claimedByNickname() == null ? "다른 운영자" : item.claimedByNickname()) + "님이 입력 중입니다.");
    }
    content.claimIntake(id, actor.userId());
    return item(id);
  }

  /** 입력을 놓는다. 자기가 잡은 항목만. */
  public IntakeRow release(AdminActor actor, long id) {
    IntakeRow item = lockOpen(id);
    if (item.claimedBy() != null && !item.claimedBy().equals(actor.userId())) {
      throw new ApiException(ProblemCode.INTAKE_ALREADY_CLAIMED, "다른 운영자가 입력 중입니다.");
    }
    content.releaseIntake(id);
    return item(id);
  }

  /** 대기열에서 뺀다(사유는 활동 기록에). */
  public IntakeRow skip(AdminActor actor, long id, String reason) {
    lockOpen(id);
    if (!content.isActiveCode("skip_reason", reason)) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "없는 제외 사유입니다: " + reason);
    }
    content.updateIntakeStatus(id, "skipped");
    audit.record(actor, "skip", "intake_queue", id, null, Map.of("reason", reason));
    return item(id);
  }

  private IntakeRow lockOpen(long id) {
    IntakeRow item = content.lockIntakeItem(id);
    if (item == null) {
      throw CatalogAdminService.notFound("대기열 항목");
    }
    if (!"waiting".equals(item.status()) && !"in_progress".equals(item.status())) {
      throw new ApiException(ProblemCode.STATE_CONFLICT, "이미 끝난 항목입니다.");
    }
    return item;
  }

  private IntakeRow item(long id) {
    IntakeRow row = content.findIntakeItem(id);
    if (row == null) {
      throw CatalogAdminService.notFound("대기열 항목");
    }
    return row;
  }
}
