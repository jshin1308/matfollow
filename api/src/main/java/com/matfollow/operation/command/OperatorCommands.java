package com.matfollow.operation.command;

import com.matfollow.operation.Permission;
import com.matfollow.operation.application.OperatorRegistrar;
import com.matfollow.operation.application.OperatorRegistrar.Registered;
import com.matfollow.operation.application.PasskeyResetService;
import com.matfollow.operation.persistence.AdminAuditLogEntry;
import com.matfollow.operation.persistence.AdminAuditLogMapper;
import com.matfollow.operation.persistence.AdminMapper;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 일회용 관리 명령(FR-AUTH-05, POL-AUTH-06 ④, 결정 기록 0023). Cloud Run Job이 API 이미지를 웹 서버 없이 실행해 부른다. 개인 식별
 * 값(공급자의 사용자 번호)은 실행 때 환경 변수로만 받고 저장소와 로그에 남기지 않는다.
 */
@Component
public class OperatorCommands {

  /** 운영자 로그인에 여는 공급자(OperatorOidcUserService와 같음). */
  static final Set<String> PROVIDERS = Set.of("kakao", "google");

  /** 관리 명령이 남기는 활동 기록의 접속지. 네트워크 요청이 아니라는 뜻이다. */
  static final String COMMAND_CLIENT_IP = "0.0.0.0";

  private final OperatorRegistrar registrar;
  private final PasskeyResetService passkeyResets;
  private final AdminMapper admins;
  private final AdminAuditLogMapper auditLogs;

  OperatorCommands(
      OperatorRegistrar registrar,
      PasskeyResetService passkeyResets,
      AdminMapper admins,
      AdminAuditLogMapper auditLogs) {
    this.registrar = registrar;
    this.passkeyResets = passkeyResets;
    this.admins = admins;
    this.auditLogs = auditLogs;
  }

  /**
   * 첫 소유자를 만든다. 활성 소유자가 이미 있으면 아무것도 바꾸지 않고 {@link IllegalStateException}. 활동 기록은 새 소유자 이름으로 {@code
   * bootstrap_owner}({@code detail.via = command}).
   *
   * @return 새 소유자의 공개 회원 번호
   */
  @Transactional
  public String bootstrapOwner(String provider, String subject, String nickname) {
    if (!PROVIDERS.contains(provider)) {
      throw new IllegalArgumentException("공급자는 kakao 또는 google이어야 합니다");
    }
    if (subject == null || subject.isBlank() || subject.length() > 255) {
      throw new IllegalArgumentException("공급자의 사용자 번호가 비었거나 너무 깁니다");
    }
    if (nickname == null || nickname.isBlank() || nickname.length() > 30) {
      throw new IllegalArgumentException("화면 이름은 1자 이상 30자 이하여야 합니다");
    }
    admins.lockOwnerRole();
    if (admins.countActiveOwners() > 0) {
      throw new IllegalStateException("이미 활성 소유자가 있습니다. 운영자는 관리자 화면의 초대로 더합니다");
    }
    Registered registered =
        registrar
            .register(provider, subject, nickname, Permission.OWNER_ROLE, null)
            .orElseThrow(() -> new IllegalStateException("이 계정은 탈퇴했거나 이미 운영자로 지정돼 있습니다"));
    auditLogs.insert(
        new AdminAuditLogEntry(
            registered.identity().userId(),
            "bootstrap_owner",
            "admins",
            Long.toString(registered.adminId()),
            registered.identity().userId(),
            COMMAND_CLIENT_IP,
            null,
            "{\"via\": \"command\"}"));
    return registered.identity().publicId();
  }

  /** 운영자의 패스키를 초기화한다(소유자가 모두 로그인하지 못할 때). */
  public PasskeyResetService.ResetResult resetPasskeys(String publicId, String reason) {
    if (reason == null || reason.isBlank() || reason.length() > 200) {
      throw new IllegalArgumentException("사유는 1자 이상 200자 이하여야 합니다");
    }
    return passkeyResets.resetByCommand(publicId, reason);
  }
}
