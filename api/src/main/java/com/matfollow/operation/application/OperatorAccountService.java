package com.matfollow.operation.application;

import com.matfollow.operation.Permission;
import com.matfollow.operation.persistence.AdminAuditLogEntry;
import com.matfollow.operation.persistence.AdminAuditLogMapper;
import com.matfollow.operation.persistence.OperatorAccountMapper;
import com.matfollow.operation.persistence.OperatorIdentityRow;
import java.net.InetAddress;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 운영자 로그인과 계정 확인(F-14, F-15). Phase 1은 등록된 운영자만 로그인하고 행을 새로 만들지 않는다(POL-ACCT-07). 예외인 초대 등록은 {@link
 * InvitationService}가 한다.
 */
@Service
public class OperatorAccountService {

  private final OperatorAccountMapper accounts;
  private final AdminAuditLogMapper auditLogs;

  public OperatorAccountService(OperatorAccountMapper accounts, AdminAuditLogMapper auditLogs) {
    this.accounts = accounts;
    this.auditLogs = auditLogs;
  }

  /** 소셜 계정으로 로그인할 수 있는 운영자를 찾는다. 없으면 비어 있고 아무것도 쓰지 않는다. */
  @Transactional(readOnly = true)
  public Optional<OperatorIdentityRow> findLoginIdentity(String provider, String subject) {
    return accounts.findLoginIdentity(provider, subject);
  }

  /** 로그인 성공: 마지막 로그인 시각과 활동 기록({@code login})을 같은 트랜잭션에서 남긴다. */
  @Transactional
  public void recordLogin(long identityId, UUID userId, String publicId, InetAddress clientIp) {
    accounts.markLoggedIn(identityId);
    auditLogs.insert(
        new AdminAuditLogEntry(
            userId, "login", "users", publicId, null, clientIp.getHostAddress(), null, null));
  }

  /** 지금 활성인 운영자와 권한. 해제·탈퇴했으면 비어 있다. */
  @Transactional(readOnly = true)
  public Optional<OperatorProfile> findActiveOperator(UUID userId) {
    return accounts
        .findActiveOperator(userId)
        .map(row ->
            new OperatorProfile(
                row.userId(),
                row.publicId(),
                row.nickname(),
                row.roleCode(),
                row.roleName(),
                permissionsOf(row.roleCode())));
  }

  private List<String> permissionsOf(String roleCode) {
    if (Permission.OWNER_ROLE.equals(roleCode)) {
      return Arrays.stream(Permission.values()).map(Permission::value).sorted().toList();
    }
    // 코드에 없는 이름은 권한으로 치지 않는다(목록의 원본은 코드).
    return accounts.findRolePermissions(roleCode).stream()
        .filter(value -> Permission.fromValue(value).isPresent())
        .toList();
  }
}
