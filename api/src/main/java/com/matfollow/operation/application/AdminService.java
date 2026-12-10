package com.matfollow.operation.application;

import com.matfollow.operation.Permission;
import com.matfollow.operation.persistence.AdminAuditLogEntry;
import com.matfollow.operation.persistence.AdminAuditLogMapper;
import com.matfollow.operation.persistence.AdminMapper;
import com.matfollow.operation.persistence.AdminRow;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.web.Etags;
import java.net.InetAddress;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 관리자 지정 목록과 해제(F-15, FR-ADMIN-35). 해제하면 그 사람의 로그인 세션을 모두 지운다(F-14 7번). 마지막 소유자는 해제할 수 없다. */
@Service
public class AdminService {

  private final AdminMapper admins;
  private final AdminAuditLogMapper auditLogs;
  private final FindByIndexNameSessionRepository<? extends Session> sessions;

  public AdminService(
      AdminMapper admins,
      AdminAuditLogMapper auditLogs,
      FindByIndexNameSessionRepository<? extends Session> sessions) {
    this.admins = admins;
    this.auditLogs = auditLogs;
    this.sessions = sessions;
  }

  /** 요청한 운영자. */
  public record Actor(UUID userId, String publicId) {}

  /** 관리자 지정 한 건. {@code etag}는 고칠 때 {@code If-Match}로 보낸다. */
  public record AdminView(
      long id,
      UUID userId,
      String publicId,
      String nickname,
      String roleCode,
      String roleName,
      Instant startsAt,
      @Nullable Instant endsAt,
      String etag) {}

  /** 끝나지 않은 관리자 지정. */
  @Transactional(readOnly = true)
  public List<AdminView> list() {
    return admins.findActiveAdmins().stream().map(AdminService::view).toList();
  }

  /** 코드에 정의된 권한 이름. */
  public List<String> permissions() {
    return java.util.Arrays.stream(Permission.values()).map(Permission::value).toList();
  }

  /**
   * 관리자 지정을 끝내고 그 사람의 세션을 모두 지운다. 이미 끝났으면 409, 마지막 소유자면 422 {@code LAST_OWNER_REQUIRED}. 활동 기록은
   * {@code revoke}.
   */
  @Transactional
  public AdminView revoke(
      Actor actor, long adminId, @Nullable String ifMatch, InetAddress clientIp) {
    admins.lockOwnerRole();
    AdminRow target =
        admins
            .lockAdmin(adminId)
            .orElseThrow(() -> new ApiException(ProblemCode.NOT_FOUND, "관리자 지정을 찾을 수 없습니다."));
    Etags.requireMatch(ifMatch, view(target).etag());
    if (target.endsAt() != null) {
      throw new ApiException(ProblemCode.STATE_CONFLICT, "이미 해제된 지정입니다.");
    }
    if (Permission.OWNER_ROLE.equals(target.roleCode()) && admins.countActiveOwners() <= 1) {
      throw new ApiException(
          ProblemCode.LAST_OWNER_REQUIRED, "마지막 소유자는 해제할 수 없습니다. 다른 소유자를 먼저 지정하세요.");
    }
    admins.endAdmin(adminId);
    auditLogs.insert(
        new AdminAuditLogEntry(
            actor.userId(),
            "revoke",
            "admins",
            Long.toString(adminId),
            target.userId(),
            clientIp.getHostAddress(),
            null,
            null));
    sessions.findByPrincipalName(target.userId().toString()).keySet().forEach(sessions::deleteById);
    return view(admins.lockAdmin(adminId).orElseThrow());
  }

  private static AdminView view(AdminRow row) {
    return new AdminView(
        row.id(),
        row.userId(),
        row.publicId(),
        row.nickname(),
        row.roleCode(),
        row.roleName(),
        row.startsAt(),
        row.endsAt(),
        etag(row));
  }

  /** 관리자 지정의 ETag. */
  static String etag(AdminRow row) {
    return Etags.of("admins", row.id(), row.updatedAt(), row.endsAt());
  }
}
