package com.matfollow.operation.application;

import com.matfollow.operation.application.AdminService.Actor;
import com.matfollow.operation.persistence.AdminAuditLogEntry;
import com.matfollow.operation.persistence.AdminAuditLogMapper;
import com.matfollow.operation.persistence.AdminMapper;
import com.matfollow.operation.persistence.AdminRow;
import com.matfollow.operation.persistence.MailOutboxMapper;
import com.matfollow.operation.persistence.PasskeyMapper;
import com.matfollow.operation.persistence.SiteSettingMapper;
import com.matfollow.operation.persistence.SiteSettingRow;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.web.Etags;
import java.net.InetAddress;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 패스키 분실 복구(POL-AUTH-06, FR-AUTH-05, 결정 기록 0023). 운영자의 패스키를 모두 지우고 세션을 모두 끊는다. 운영자는 다음 로그인 때 1단계
 * 세션으로 새 패스키를 등록한다(첫 패스키 예외, 결정 기록 0020).
 *
 * <ul>
 *   <li>관리자 화면: 다른 소유자({@code admin.manage})가 별도 경로로 본인임을 확인한 뒤 사유와 함께 한다. 자기 패스키는 여기서 지울 수 없다.
 *   <li>관리 명령: 소유자가 모두 로그인하지 못할 때 API 이미지의 일회성 실행으로 한다.
 *   <li>어느 쪽이든 활동 기록 {@code passkey_reset}을 남기고, 운영 알림 받는 주소({@code operator_alert_emails}) 모두에 알림
 *       메일을 같은 트랜잭션에서 발송함에 넣는다. 알림은 복구의 필수 요건이라(NIST SP 800-63B-4 4.2) 받는 주소가 없으면 하지 않는다.
 * </ul>
 */
@Service
public class PasskeyResetService {

  /** 메일 템플릿 이름. */
  static final String TEMPLATE = "passkey_reset";

  /** 관리 명령이 남기는 활동 기록의 접속지. 네트워크 요청이 아니라는 뜻이다. */
  static final String COMMAND_CLIENT_IP = "0.0.0.0";

  private static final String ALERT_EMAILS = "operator_alert_emails";

  private final AdminMapper admins;
  private final PasskeyMapper passkeys;
  private final SiteSettingMapper settings;
  private final MailOutboxMapper mails;
  private final AdminAuditLogMapper auditLogs;
  private final FindByIndexNameSessionRepository<? extends Session> sessions;
  private final JsonMapper jsonMapper;

  public PasskeyResetService(
      AdminMapper admins,
      PasskeyMapper passkeys,
      SiteSettingMapper settings,
      MailOutboxMapper mails,
      AdminAuditLogMapper auditLogs,
      FindByIndexNameSessionRepository<? extends Session> sessions,
      JsonMapper jsonMapper) {
    this.admins = admins;
    this.passkeys = passkeys;
    this.settings = settings;
    this.mails = mails;
    this.auditLogs = auditLogs;
    this.sessions = sessions;
    this.jsonMapper = jsonMapper;
  }

  /** 초기화 결과. */
  public record ResetResult(String publicId, int removedPasskeys, int notified) {}

  /**
   * 관리자 화면에서 다른 운영자의 패스키를 초기화한다. 지정이 없거나 끝났으면 404·409, 자기 자신이거나 알림 받는 주소가 없으면 422 {@code
   * BUSINESS_RULE_VIOLATION}.
   */
  @Transactional
  public ResetResult resetByOwner(
      Actor actor, long adminId, @Nullable String ifMatch, String reason, InetAddress clientIp) {
    AdminRow target =
        admins
            .lockAdmin(adminId)
            .orElseThrow(() -> new ApiException(ProblemCode.NOT_FOUND, "관리자 지정을 찾을 수 없습니다."));
    Etags.requireMatch(ifMatch, AdminService.etag(target));
    if (target.endsAt() != null) {
      throw new ApiException(ProblemCode.STATE_CONFLICT, "해제된 지정입니다.");
    }
    if (target.userId().equals(actor.userId())) {
      throw new ApiException(
          ProblemCode.BUSINESS_RULE_VIOLATION, "자기 패스키는 초기화할 수 없습니다. 다른 소유자에게 요청하세요.");
    }
    List<String> recipients = recipients();
    if (recipients.isEmpty()) {
      throw new ApiException(
          ProblemCode.BUSINESS_RULE_VIOLATION, "운영 알림 받는 주소가 없습니다. 운영 설정에서 먼저 정하세요.");
    }
    return reset(target, actor.userId(), clientIp.getHostAddress(), reason, "owner", recipients);
  }

  /**
   * 관리 명령으로 운영자의 패스키를 초기화한다. 활성 운영자가 아니거나 알림 받는 주소가 없으면 예외를 던지고 아무것도 바꾸지 않는다. 활동 기록의 {@code
   * admin_id}는 대상 운영자 자신이고 {@code detail.via}가 {@code command}다.
   */
  @Transactional
  public ResetResult resetByCommand(String publicId, String reason) {
    AdminRow target =
        admins
            .lockOpenAdminByPublicId(publicId)
            .orElseThrow(() -> new IllegalArgumentException("활성 운영자가 아닙니다: " + publicId));
    List<String> recipients = recipients();
    if (recipients.isEmpty()) {
      throw new IllegalStateException("운영 알림 받는 주소(operator_alert_emails)가 없어 복구 알림을 보낼 수 없습니다");
    }
    return reset(target, target.userId(), COMMAND_CLIENT_IP, reason, "command", recipients);
  }

  private ResetResult reset(
      AdminRow target,
      UUID auditActor,
      String clientIp,
      String reason,
      String via,
      List<String> recipients) {
    String name = target.userId().toString();
    // 같은 운영자의 등록·해제와 겹치지 않게 패스키 사용자 행을 먼저 잠근다(PasskeyService와 같은 순서).
    passkeys.lockUserEntity(name);
    int removed = passkeys.deleteAllPasskeysByName(name);
    Map<String, Object> detail = new LinkedHashMap<>();
    detail.put("via", via);
    detail.put("removedPasskeys", removed);
    auditLogs.insert(
        new AdminAuditLogEntry(
            auditActor,
            "passkey_reset",
            "users",
            target.publicId(),
            target.userId(),
            clientIp,
            reason,
            jsonMapper.writeValueAsString(detail)));
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("publicId", target.publicId());
    payload.put("nickname", target.nickname());
    payload.put("via", via);
    payload.put("resetAt", Instant.now().toString());
    String payloadJson = jsonMapper.writeValueAsString(payload);
    recipients.forEach(to -> mails.enqueue(TEMPLATE, to, payloadJson));
    sessions.findByPrincipalName(name).keySet().forEach(sessions::deleteById);
    return new ResetResult(target.publicId(), removed, recipients.size());
  }

  private List<String> recipients() {
    List<String> result = new ArrayList<>();
    for (SiteSettingRow row : settings.findByKeys(List.of(ALERT_EMAILS))) {
      JsonNode list = jsonMapper.readTree(row.value()).path("recipients");
      list.forEach(email -> {
        if (email.isString() && !email.asString().isBlank()) {
          result.add(email.asString());
        }
      });
    }
    return List.copyOf(result);
  }
}
