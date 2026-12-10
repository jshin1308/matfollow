package com.matfollow.operation.application;

import com.matfollow.operation.application.AdminService.Actor;
import com.matfollow.operation.persistence.AdminAuditLogEntry;
import com.matfollow.operation.persistence.AdminAuditLogMapper;
import com.matfollow.operation.persistence.IdentityUserRow;
import com.matfollow.operation.persistence.InvitationMapper;
import com.matfollow.operation.persistence.InvitationRow;
import com.matfollow.operation.persistence.OperatorIdentityRow;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.id.PublicIds;
import com.matfollow.shared.web.Etags;
import java.net.InetAddress;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 초대 링크로 운영자 등록(F-15, 결정 기록 0022). 소유자가 역할을 정해 초대를 만들면 1회용 토큰이 한 번만 나가고, 받은 사람이 그 링크로 소셜 로그인하면
 * 회원·소셜 계정 연결·관리자 지정이 한 트랜잭션에서 생긴다.
 *
 * <p>토큰은 256비트 보안 난수이고 DB에는 SHA-256 해시만 둔다. 7일 뒤 만료되고, 쓰거나 취소하면 다시 쓸 수 없다(OWASP Forgot Password
 * Cheat Sheet의 토큰 규칙과 같음).
 */
@Service
public class InvitationService {

  /** 초대를 확인한 세션에 초대 번호를 담는 속성 이름. 로그인 콜백이 꺼내 쓰고 지운다. */
  public static final String SESSION_ATTRIBUTE = InvitationService.class.getName() + ".invitation";

  /** 초대 유효 기간(일). */
  static final int VALID_DAYS = 7;

  private static final int TOKEN_BYTES = 32;
  private static final int PUBLIC_ID_ATTEMPTS = 5;
  private static final SecureRandom RANDOM = new SecureRandom();

  private final InvitationMapper invitations;
  private final AdminAuditLogMapper auditLogs;

  public InvitationService(InvitationMapper invitations, AdminAuditLogMapper auditLogs) {
    this.invitations = invitations;
    this.auditLogs = auditLogs;
  }

  /** 초대 한 건. {@code etag}는 취소할 때 {@code If-Match}로 보낸다. */
  public record InvitationView(
      long id,
      String roleCode,
      String roleName,
      String nickname,
      String createdByPublicId,
      String status,
      Instant createdAt,
      Instant expiresAt,
      @Nullable Instant acceptedAt,
      @Nullable String acceptedPublicId,
      @Nullable Instant revokedAt,
      String etag) {}

  /** 만든 초대와 토큰 원문. 토큰은 이때 한 번만 준다. */
  public record CreatedInvitation(InvitationView invitation, String token) {}

  /** 초대를 만든다. 없거나 지운 역할이면 422 {@code BUSINESS_RULE_VIOLATION}. 활동 기록은 {@code invite}. */
  @Transactional
  public CreatedInvitation create(
      Actor actor, String roleCode, String nickname, InetAddress clientIp) {
    if (invitations.lockLiveRoleForShare(roleCode) == null) {
      throw new ApiException(ProblemCode.BUSINESS_RULE_VIOLATION, "없는 역할입니다: " + roleCode);
    }
    byte[] token = new byte[TOKEN_BYTES];
    RANDOM.nextBytes(token);
    long id =
        invitations.insertInvitation(sha256(token), roleCode, nickname, actor.userId(), VALID_DAYS);
    auditLogs.insert(
        new AdminAuditLogEntry(
            actor.userId(),
            "invite",
            "admin_invitations",
            Long.toString(id),
            null,
            clientIp.getHostAddress(),
            null,
            null));
    return new CreatedInvitation(
        view(invitations.lockInvitation(id).orElseThrow()),
        Base64.getUrlEncoder().withoutPadding().encodeToString(token));
  }

  /** 초대 목록. 최근 것부터. 토큰은 들어 있지 않다. */
  @Transactional(readOnly = true)
  public List<InvitationView> list() {
    return invitations.findInvitations().stream().map(InvitationService::view).toList();
  }

  /** 대기 중인 초대를 취소한다. 이미 끝났으면 409. 활동 기록은 {@code revoke}. */
  @Transactional
  public InvitationView revoke(
      Actor actor, long id, @Nullable String ifMatch, InetAddress clientIp) {
    InvitationRow target =
        invitations
            .lockInvitation(id)
            .orElseThrow(() -> new ApiException(ProblemCode.NOT_FOUND, "초대를 찾을 수 없습니다."));
    Etags.requireMatch(ifMatch, view(target).etag());
    if (invitations.revokeInvitation(id, actor.userId()) == 0) {
      throw new ApiException(ProblemCode.STATE_CONFLICT, "이미 쓰였거나 취소된 초대입니다.");
    }
    auditLogs.insert(
        new AdminAuditLogEntry(
            actor.userId(),
            "revoke",
            "admin_invitations",
            Long.toString(id),
            null,
            clientIp.getHostAddress(),
            null,
            null));
    return view(invitations.lockInvitation(id).orElseThrow());
  }

  /**
   * 초대 링크의 토큰을 확인하고 초대 번호를 돌려준다. 형식이 틀리거나, 없거나, 쓰였거나, 취소·만료됐으면 모두 같은 400 {@code
   * INVITATION_INVALID}(어느 쪽인지 알려 주지 않는다). 아무것도 쓰지 않는다.
   */
  @Transactional(readOnly = true)
  public long claim(String token) {
    byte[] raw;
    try {
      raw = Base64.getUrlDecoder().decode(token);
    } catch (IllegalArgumentException ex) {
      throw invalid();
    }
    if (raw.length != TOKEN_BYTES) {
      throw invalid();
    }
    return invitations.findClaimableId(sha256(raw)).orElseThrow(InvitationService::invalid);
  }

  /**
   * 초대를 받아들여 그 소셜 계정을 운영자로 등록한다. 초대를 잠그고 다시 확인하므로 같은 초대로 두 번 등록되지 않는다. 쓸 수 없는 초대면 비어 있고 아무것도 쓰지
   * 않는다.
   *
   * <ul>
   *   <li>소셜 계정이 이미 있으면 그 회원을 쓴다(해제됐다가 다시 초대된 운영자). 탈퇴한 회원이거나 이미 관리자로 지정돼 있으면 받아들이지 않는다.
   *   <li>없으면 회원(화면 이름은 초대에 적은 값)과 소셜 계정 연결을 만든다.
   *   <li>관리자 지정을 지금부터 새로 넣고({@code granted_by}는 초대한 사람), 활동 기록 {@code grant}를 초대한 사람 이름으로 남긴다.
   * </ul>
   */
  @Transactional
  public Optional<OperatorIdentityRow> accept(
      long id, String provider, String subject, InetAddress clientIp) {
    Optional<InvitationRow> locked = invitations.lockInvitation(id);
    if (locked.isEmpty() || !"pending".equals(locked.get().status())) {
      return Optional.empty();
    }
    InvitationRow invitation = locked.get();
    if (invitations.lockLiveRoleForShare(invitation.roleCode()) == null) {
      return Optional.empty();
    }
    Optional<IdentityUserRow> existing = invitations.findIdentityUser(provider, subject);
    OperatorIdentityRow identity;
    if (existing.isPresent()) {
      IdentityUserRow row = existing.get();
      if (!"active".equals(row.userStatus()) || invitations.hasOpenAdmin(row.userId())) {
        return Optional.empty();
      }
      identity = new OperatorIdentityRow(row.identityId(), row.userId(), row.publicId());
    } else {
      identity = register(invitation.nickname(), provider, subject);
    }
    long adminId =
        invitations.insertAdmin(identity.userId(), invitation.roleCode(), invitation.createdBy());
    invitations.acceptInvitation(id, identity.userId());
    auditLogs.insert(
        new AdminAuditLogEntry(
            invitation.createdBy(),
            "grant",
            "admins",
            Long.toString(adminId),
            identity.userId(),
            clientIp.getHostAddress(),
            null,
            null));
    return Optional.of(identity);
  }

  private OperatorIdentityRow register(String nickname, String provider, String subject) {
    for (int attempt = 0; attempt < PUBLIC_ID_ATTEMPTS; attempt++) {
      String publicId = PublicIds.next();
      Optional<UUID> userId = invitations.insertUser(publicId, nickname);
      if (userId.isPresent()) {
        long identityId = invitations.insertIdentity(userId.get(), provider, subject);
        return new OperatorIdentityRow(identityId, userId.get(), publicId);
      }
    }
    throw new IllegalStateException("공개 번호를 만들지 못했습니다");
  }

  private static ApiException invalid() {
    return new ApiException(ProblemCode.INVITATION_INVALID, "쓸 수 없는 초대입니다. 소유자에게 새 초대를 받으세요.");
  }

  private static byte[] sha256(byte[] value) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(value);
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException(ex);
    }
  }

  private static InvitationView view(InvitationRow row) {
    return new InvitationView(
        row.id(),
        row.roleCode(),
        row.roleName(),
        row.nickname(),
        row.createdByPublicId(),
        row.status(),
        row.createdAt(),
        row.expiresAt(),
        row.acceptedAt(),
        row.acceptedPublicId(),
        row.revokedAt(),
        Etags.of("admin_invitations", row.id(), row.updatedAt(), row.status()));
  }
}
