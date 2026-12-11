package com.matfollow.place.application;

import com.matfollow.place.persistence.LicenseCandidateRow;
import com.matfollow.place.persistence.LicenseSyncMapper;
import com.matfollow.place.persistence.PlaceAdminMapper;
import com.matfollow.place.persistence.SyncRunRow;
import com.matfollow.shared.audit.AuditTrail;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.security.AdminActor;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 인허가 연결 후보 처리(설계 문서 F-04 5단계, FR-ADMIN-17)와 정기 작업 기록 읽기(FR-ADMIN-28). 후보는 자동으로 합치지 않는다. 연결하면 그 가게가
 * 인허가 가게가 되어 그때부터 폐업이 자동 반영되고, 거절하면 다시 후보로 올리지 않는다.
 */
@Service
public class LicenseCandidateService {

  private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

  private final LicenseSyncMapper license;
  private final PlaceAdminMapper places;
  private final AuditTrail audit;

  public LicenseCandidateService(
      LicenseSyncMapper license, PlaceAdminMapper places, AuditTrail audit) {
    this.license = license;
    this.places = places;
    this.audit = audit;
  }

  @Transactional(readOnly = true)
  public List<LicenseCandidateRow> pending(int limit) {
    return license.pendingCandidates(limit);
  }

  @Transactional(readOnly = true)
  public List<SyncRunRow> recentRuns(int limit) {
    return license.recentRuns(limit);
  }

  @Transactional
  public void link(AdminActor actor, long id) {
    LicenseCandidateRow candidate = lockPending(id);
    String linked = places.findActivePublicIdByLicense(candidate.mgmtNo());
    if (linked != null) {
      throw new ApiException(
          ProblemCode.LICENSE_ALREADY_LINKED,
          "이미 다른 가게에 연결된 인허가입니다: " + linked,
          Map.of("existing", Map.of("publicId", linked)));
    }
    if (license.linkPlaceToLicense(candidate.placeId(), candidate.mgmtNo(), actor.userId()) == 0) {
      throw new ApiException(ProblemCode.STATE_CONFLICT, "이미 인허가와 연결된 가게입니다.");
    }
    license.decideCandidate(id, "linked", actor.userId());
    if (!candidate.licenseOpen()) {
      places.insertStatusEvent(
          candidate.placeId(),
          "closed",
          "license",
          LocalDate.now(SEOUL),
          "인허가 " + candidate.mgmtNo() + " 연결(폐업)",
          actor.userId());
    }
    audit.record(
        actor,
        "link",
        "place_license_candidates",
        id,
        null,
        Map.of("place", candidate.placePublicId(), "licenseMgmtNo", candidate.mgmtNo()));
  }

  @Transactional
  public void reject(AdminActor actor, long id) {
    LicenseCandidateRow candidate = lockPending(id);
    license.decideCandidate(id, "rejected", actor.userId());
    audit.record(
        actor,
        "reject",
        "place_license_candidates",
        id,
        null,
        Map.of("place", candidate.placePublicId(), "licenseMgmtNo", candidate.mgmtNo()));
  }

  private LicenseCandidateRow lockPending(long id) {
    @Nullable LicenseCandidateRow candidate = license.lockCandidate(id);
    if (candidate == null) {
      throw new ApiException(ProblemCode.NOT_FOUND, "연결 후보를 찾을 수 없습니다.");
    }
    if (!"pending".equals(candidate.status())) {
      throw new ApiException(ProblemCode.STATE_CONFLICT, "이미 처리한 연결 후보입니다.");
    }
    return candidate;
  }
}
