package com.matfollow.place.application;

import com.matfollow.place.persistence.PlaceAdminMapper;
import com.matfollow.place.persistence.PlaceRow;
import com.matfollow.place.persistence.RestrictionMapper;
import com.matfollow.place.persistence.RestrictionRow;
import com.matfollow.shared.audit.AuditTrail;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.security.AdminActor;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 노출 조치(설계 문서 F-06, FR-ADMIN-22, POL-RESTRICT). 약한 단계부터 건다: 순위 제외 → (리뷰 닫기, Phase 2) → 기간 숨김(90일
 * 이내) → 기간 없는 숨김(예외 사유만). 조치는 쌓기만 하고, 일찍 끝낼 때는 끝나는 시각을 지금으로 당긴다. 공개 API는 "지금 유효한" 조치를 시각으로 판단하므로 끝난
 * 조치는 저절로 풀린다.
 */
@Service
public class RestrictionService {

  static final Set<String> KINDS = Set.of("ranking_excluded", "reviews_closed", "hidden");
  static final Set<String> INDEFINITE_HIDE_REASONS =
      Set.of("privacy", "safety", "legal", "evidence_gone");
  static final Duration MAX_HIDE = Duration.ofDays(90);
  private static final String TABLE = "place_restrictions";

  private final RestrictionMapper restrictions;
  private final PlaceAdminMapper places;
  private final AuditTrail audit;
  private final Clock clock = Clock.systemUTC();

  public RestrictionService(
      RestrictionMapper restrictions, PlaceAdminMapper places, AuditTrail audit) {
    this.restrictions = restrictions;
    this.places = places;
    this.audit = audit;
  }

  /** 새 조치 값. 시작을 비우면 지금부터. */
  public record NewRestriction(
      String kind,
      String reasonCode,
      @Nullable Instant startsAt,
      @Nullable Instant endsAt,
      @Nullable Long inquiryId) {}

  @Transactional(readOnly = true)
  public List<RestrictionRow> list(String placePublicId) {
    return restrictions.findByPlace(place(placePublicId).id());
  }

  @Transactional(readOnly = true)
  public List<RestrictionMapper.Reason> reasons() {
    return restrictions.activeReasons();
  }

  @Transactional
  public RestrictionRow apply(AdminActor actor, String placePublicId, NewRestriction input) {
    PlaceRow place = place(placePublicId);
    if (!KINDS.contains(input.kind())) {
      throw invalid("kind는 ranking_excluded·reviews_closed·hidden입니다.");
    }
    if (!restrictions.activeReasonCode(input.reasonCode())) {
      throw invalid("공통 코드 restriction_reason에 없는 사유입니다: " + input.reasonCode());
    }
    Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    Instant starts = input.startsAt() != null ? input.startsAt() : now;
    Instant ends = input.endsAt();
    if (ends != null && !ends.isAfter(starts)) {
      throw invalid("끝나는 때는 시작보다 뒤여야 합니다.");
    }
    if (ends != null && ends.isBefore(now)) {
      throw invalid("이미 끝난 기간으로는 조치를 걸 수 없습니다.");
    }
    if ("hidden".equals(input.kind())) {
      if (ends == null && !INDEFINITE_HIDE_REASONS.contains(input.reasonCode())) {
        throw new ApiException(
            ProblemCode.RESTRICTION_PERIOD_INVALID,
            "기간 없는 숨김은 개인정보·안전·법적 요청·근거 소멸 사유만 됩니다. 끝나는 때를 정해 주세요(90일 이내).");
      }
      if (ends != null && Duration.between(starts, ends).compareTo(MAX_HIDE) > 0) {
        throw new ApiException(ProblemCode.RESTRICTION_PERIOD_INVALID, "기간 숨김은 90일까지입니다.");
      }
    }
    long id =
        restrictions.insert(
            place.id(),
            input.kind(),
            input.reasonCode(),
            input.inquiryId(),
            starts,
            ends,
            actor.userId());
    Map<String, Object> detail = new HashMap<>();
    detail.put("place", placePublicId);
    detail.put("kind", input.kind());
    detail.put("reason", input.reasonCode());
    detail.put("endsAt", String.valueOf(ends));
    audit.record(
        actor, "hidden".equals(input.kind()) ? "hide" : "restrict", TABLE, id, null, detail);
    return requireRow(restrictions.lock(id));
  }

  /** 일찍 끝내기. 이미 끝났으면 409. */
  @Transactional
  public RestrictionRow end(AdminActor actor, long id) {
    RestrictionRow row = requireRow(restrictions.lock(id));
    Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    if (row.endsAt() != null && !row.endsAt().isAfter(now)) {
      throw new ApiException(ProblemCode.STATE_CONFLICT, "이미 끝난 조치입니다.");
    }
    // 아직 시작하지 않은 조치는 시작 시각 바로 뒤로 끝내 기간 CHECK(ends_at > starts_at)를 지킨다.
    Instant ends = now.isAfter(row.startsAt()) ? now : row.startsAt().plus(1, ChronoUnit.MICROS);
    restrictions.end(id, ends, actor.userId());
    audit.record(actor, "end", TABLE, id);
    return requireRow(restrictions.lock(id));
  }

  private PlaceRow place(String publicId) {
    PlaceRow place = places.findByPublicId(publicId);
    if (place == null) {
      throw new ApiException(ProblemCode.NOT_FOUND, "가게를 찾을 수 없습니다.");
    }
    return place;
  }

  private static RestrictionRow requireRow(@Nullable RestrictionRow row) {
    if (row == null) {
      throw new ApiException(ProblemCode.NOT_FOUND, "노출 조치를 찾을 수 없습니다.");
    }
    return row;
  }

  private static ApiException invalid(String detail) {
    return new ApiException(ProblemCode.VALIDATION_FAILED, detail);
  }
}
