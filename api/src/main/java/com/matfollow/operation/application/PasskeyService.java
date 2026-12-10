package com.matfollow.operation.application;

import com.matfollow.operation.persistence.AdminAuditLogEntry;
import com.matfollow.operation.persistence.AdminAuditLogMapper;
import com.matfollow.operation.persistence.PasskeyMapper;
import com.matfollow.operation.persistence.PasskeyRow;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import java.net.InetAddress;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.webauthn.api.AuthenticatorAttestationResponse;
import org.springframework.security.web.webauthn.api.CredentialRecord;
import org.springframework.security.web.webauthn.api.PublicKeyCredential;
import org.springframework.security.web.webauthn.api.PublicKeyCredentialCreationOptions;
import org.springframework.security.web.webauthn.management.ImmutablePublicKeyCredentialCreationOptionsRequest;
import org.springframework.security.web.webauthn.management.ImmutableRelyingPartyRegistrationRequest;
import org.springframework.security.web.webauthn.management.RelyingPartyPublicKey;
import org.springframework.security.web.webauthn.management.WebAuthnRelyingPartyOperations;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * 운영자 패스키 등록·목록·해제(FR-AUTH-02, POL-AUTH-01·06, 결정 기록 0020). 검증은 Spring Security WebAuthn이 한다.
 *
 * <p>규칙:
 *
 * <ul>
 *   <li>패스키가 하나도 없으면 소셜 로그인(1단계)만 거친 세션으로 첫 패스키를 등록한다. 처음 로그인했거나 패스키를 초기화한 운영자가 이 경로를 쓴다.
 *   <li>그 밖의 등록과 해제는 패스키 인증(2단계)까지 거친 세션에서만 한다.
 *   <li>마지막 패스키는 해제할 수 없다. 모두 잃었으면 복구 절차(POL-AUTH-06)를 따른다.
 * </ul>
 *
 * <p>같은 운영자의 요청이 동시에 와도 위 규칙을 함께 통과하지 않도록 패스키 사용자 행을 잠그고 센다.
 */
@Service
public class PasskeyService {

  private static final Logger log = LoggerFactory.getLogger(PasskeyService.class);

  private final WebAuthnRelyingPartyOperations relyingParty;
  private final PasskeyMapper passkeys;
  private final AdminAuditLogMapper auditLogs;
  private final JsonMapper jsonMapper;

  public PasskeyService(
      WebAuthnRelyingPartyOperations relyingParty,
      PasskeyMapper passkeys,
      AdminAuditLogMapper auditLogs,
      JsonMapper jsonMapper) {
    this.relyingParty = relyingParty;
    this.passkeys = passkeys;
    this.auditLogs = auditLogs;
    this.jsonMapper = jsonMapper;
  }

  /** 등록할 운영자. {@code passkeyVerified}는 이 세션이 패스키 인증(2단계)을 거쳤는지다. */
  public record Registrant(UUID userId, String publicId, boolean passkeyVerified) {}

  /** 패스키 한 개. */
  public record Passkey(String id, String label, Instant createdAt, @Nullable Instant lastUsedAt) {}

  /**
   * 등록 옵션(챌린지 포함)을 만든다. 패스키 사용자가 없으면 이때 만든다(Spring Security 기본 동작). 호출한 쪽이 세션에 두었다가 {@link
   * #register}에 넘긴다.
   */
  @Transactional
  public PublicKeyCredentialCreationOptions creationOptions(
      Authentication authentication, Registrant registrant) {
    PublicKeyCredentialCreationOptions options =
        relyingParty.createPublicKeyCredentialCreationOptions(
            new ImmutablePublicKeyCredentialCreationOptionsRequest(authentication));
    requireSecondFactorUnlessFirst(registrant);
    return options;
  }

  /** 등록 응답을 검증하고 저장한다. 실패하면 400 {@code PASSKEY_INVALID}이고 아무것도 남기지 않는다. */
  @Transactional
  public Passkey register(
      Registrant registrant,
      PublicKeyCredentialCreationOptions options,
      PublicKeyCredential<AuthenticatorAttestationResponse> credential,
      String label,
      InetAddress clientIp) {
    if (!registrant.userId().toString().equals(options.getUser().getName())) {
      throw invalid("다른 운영자의 등록 옵션입니다");
    }
    requireSecondFactorUnlessFirst(registrant);
    CredentialRecord saved;
    try {
      saved =
          relyingParty.registerCredential(
              new ImmutableRelyingPartyRegistrationRequest(
                  options, new RelyingPartyPublicKey(credential, label)));
    } catch (DataAccessException ex) {
      throw ex;
    } catch (RuntimeException ex) {
      // webauthn4j 검증 실패(출처·챌린지·RP ID·서명 형식), 이미 등록된 자격 증명 등
      throw invalid(ex.getMessage());
    }
    String id = saved.getCredentialId().toBase64UrlString();
    audit(registrant.userId(), registrant.publicId(), "passkey_register", id, label, clientIp);
    return new Passkey(id, saved.getLabel(), saved.getCreated(), saved.getLastUsed());
  }

  /** 패스키를 하나 이상 등록했는지. */
  @Transactional(readOnly = true)
  public boolean hasPasskey(UUID userId) {
    return !passkeys.findPasskeysByName(userId.toString()).isEmpty();
  }

  /** 내 패스키. 등록 순서대로. */
  @Transactional(readOnly = true)
  public List<Passkey> list(UUID userId) {
    return passkeys.findPasskeysByName(userId.toString()).stream()
        .map(PasskeyService::toPasskey)
        .toList();
  }

  /** 내 패스키 하나를 해제한다. 내 것이 아니면 404, 마지막 하나면 422 {@code LAST_PASSKEY_REQUIRED}. */
  @Transactional
  public void delete(UUID userId, String publicId, String credentialId, InetAddress clientIp) {
    String userEntityId = passkeys.lockUserEntity(userId.toString());
    List<PasskeyRow> mine =
        (userEntityId == null) ? List.of() : passkeys.findPasskeys(userEntityId);
    PasskeyRow target =
        mine.stream()
            .filter(row -> row.credentialId().equals(credentialId))
            .findFirst()
            .orElseThrow(() -> new ApiException(ProblemCode.NOT_FOUND, "패스키를 찾을 수 없습니다."));
    if (mine.size() == 1) {
      throw new ApiException(
          ProblemCode.LAST_PASSKEY_REQUIRED, "마지막 패스키는 해제할 수 없습니다. 새 패스키를 먼저 등록하세요.");
    }
    passkeys.deletePasskey(userEntityId, credentialId);
    audit(userId, publicId, "passkey_delete", credentialId, target.label(), clientIp);
  }

  private void requireSecondFactorUnlessFirst(Registrant registrant) {
    if (registrant.passkeyVerified()) {
      return;
    }
    String userEntityId = passkeys.lockUserEntity(registrant.userId().toString());
    if (userEntityId != null && !passkeys.findPasskeys(userEntityId).isEmpty()) {
      throw new ApiException(
          ProblemCode.MFA_REQUIRED, "등록한 패스키가 있으면 패스키 인증(2단계)을 마친 뒤 새 패스키를 등록할 수 있습니다.");
    }
  }

  private void audit(
      UUID userId,
      String publicId,
      String action,
      String credentialId,
      String label,
      InetAddress clientIp) {
    String detail =
        jsonMapper.writeValueAsString(Map.of("credentialId", credentialId, "label", label));
    auditLogs.insert(
        new AdminAuditLogEntry(
            userId, action, "users", publicId, null, clientIp.getHostAddress(), null, detail));
  }

  private static ApiException invalid(String reason) {
    log.info("패스키 등록 거부: {}", reason);
    return new ApiException(ProblemCode.PASSKEY_INVALID, "패스키 등록 응답을 확인하지 못했습니다. 다시 시도하세요.");
  }

  private static Passkey toPasskey(PasskeyRow row) {
    return new Passkey(row.credentialId(), row.label(), row.created(), row.lastUsed());
  }
}
