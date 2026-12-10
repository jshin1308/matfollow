package com.matfollow.operation.web;

import com.matfollow.operation.application.OperatorProfile;
import com.matfollow.operation.application.PasskeyService;
import com.matfollow.operation.application.PasskeyService.Passkey;
import com.matfollow.operation.application.PasskeyService.Registrant;
import com.matfollow.operation.security.CurrentOperator;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.web.ApiVersions;
import com.matfollow.shared.web.ClientIpResolver;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.InetAddress;
import java.net.URI;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.webauthn.api.AuthenticatorAttestationResponse;
import org.springframework.security.web.webauthn.api.PublicKeyCredential;
import org.springframework.security.web.webauthn.api.PublicKeyCredentialCreationOptions;
import org.springframework.security.web.webauthn.jackson.WebauthnJacksonModule;
import org.springframework.security.web.webauthn.registration.HttpSessionPublicKeyCredentialCreationOptionsRepository;
import org.springframework.security.web.webauthn.registration.PublicKeyCredentialCreationOptionsRepository;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 내 패스키(API 명세서 9.1, 결정 기록 0020). 등록은 두 번 부른다: 옵션을 받아 브라우저의 {@code navigator.credentials.create()}에
 * 넘기고, 그 결과를 보낸다.
 *
 * <p>WebAuthn JSON은 Spring Security의 형식(WebAuthn Level 3 {@code
 * PublicKeyCredentialCreationOptionsJSON}· {@code RegistrationResponseJSON})을 그대로 쓴다. 등록 옵션은 서버 세션에
 * 두고 한 번만 쓴다.
 */
@RestController
class PasskeyController {

  /** Spring Security WebAuthn 형식. 앱의 다른 JSON 설정과 섞이지 않게 따로 둔다. */
  private static final JsonMapper WEBAUTHN_JSON =
      JsonMapper.builder().addModule(new WebauthnJacksonModule()).build();

  private static final JavaType REGISTRATION_CREDENTIAL =
      WEBAUTHN_JSON
          .getTypeFactory()
          .constructParametricType(
              PublicKeyCredential.class, AuthenticatorAttestationResponse.class);

  private final PasskeyService passkeys;
  private final ClientIpResolver clientIps;
  private final PublicKeyCredentialCreationOptionsRepository creationOptions =
      new HttpSessionPublicKeyCredentialCreationOptionsRepository();

  PasskeyController(PasskeyService passkeys, ClientIpResolver clientIps) {
    this.passkeys = passkeys;
    this.clientIps = clientIps;
  }

  /** 패스키 등록 요청. */
  record PasskeyRegistration(
      @Schema(description = "운영자가 알아볼 이름(예: 휴대폰, 노트북)", example = "휴대폰")
          @NotBlank
          @Size(min = 1, max = 50)
          String label,
      @Schema(
              description =
                  "navigator.credentials.create()의 결과(WebAuthn Level 3 RegistrationResponseJSON)",
              types = {"object"})
          @NotNull
          JsonNode credential) {}

  /** 내 패스키 목록. 개수가 적어 한 쪽에 모두 준다. */
  record PasskeyList(List<Passkey> items, String nextPageToken) {}

  /** 패스키 등록 옵션. 패스키가 없으면 소셜 로그인만 한 세션으로, 있으면 패스키 인증까지 한 세션으로 부른다(아니면 403 {@code MFA_REQUIRED}). */
  @PostMapping(path = "/admin/me/passkeys:createOptions", version = ApiVersions.V1)
  @ApiResponse(
      responseCode = "200",
      description = "등록 옵션",
      content =
          @Content(
              mediaType = "application/json",
              schema =
                  @Schema(
                      types = {"object"},
                      description =
                          "WebAuthn Level 3 PublicKeyCredentialCreationOptionsJSON."
                              + " PublicKeyCredential.parseCreationOptionsFromJSON()에 넘긴다")))
  ResponseEntity<JsonNode> createPasskeyOptions(
      HttpServletRequest request, HttpServletResponse response) {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    PublicKeyCredentialCreationOptions options =
        passkeys.creationOptions(authentication, registrant(request, authentication));
    creationOptions.save(request, response, options);
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(WEBAUTHN_JSON.valueToTree(options));
  }

  /** 패스키 등록. 옵션을 받은 같은 세션에서 부른다. 검증에 실패하면 400 {@code PASSKEY_INVALID}. */
  @PostMapping(path = "/admin/me/passkeys", version = ApiVersions.V1)
  @ResponseStatus(HttpStatus.CREATED)
  ResponseEntity<Passkey> registerPasskey(
      @Valid @RequestBody PasskeyRegistration body,
      HttpServletRequest request,
      HttpServletResponse response) {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    Registrant registrant = registrant(request, authentication);
    PublicKeyCredentialCreationOptions options = creationOptions.load(request);
    if (options == null) {
      throw new ApiException(ProblemCode.PASSKEY_INVALID, "등록 옵션이 없습니다. 옵션부터 다시 받으세요.");
    }
    // 챌린지는 한 번만 쓴다(WebAuthn Level 3 13.4.3).
    creationOptions.save(request, response, null);
    Passkey saved =
        passkeys.register(
            registrant, options, credential(body.credential()), body.label(), clientIp(request));
    return ResponseEntity.created(URI.create(request.getRequestURI() + "/" + saved.id()))
        .cacheControl(CacheControl.noStore())
        .body(saved);
  }

  /** 내 패스키 목록. */
  @GetMapping(path = "/admin/me/passkeys", version = ApiVersions.V1)
  ResponseEntity<PasskeyList> listPasskeys(HttpServletRequest request) {
    OperatorProfile operator = CurrentOperator.require(request);
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(new PasskeyList(passkeys.list(operator.userId()), ""));
  }

  /** 내 패스키 해제. 내 것이 아니면 404, 마지막 하나면 422 {@code LAST_PASSKEY_REQUIRED}. */
  @DeleteMapping(path = "/admin/me/passkeys/{credentialId}", version = ApiVersions.V1)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  ResponseEntity<Void> deletePasskey(
      @PathVariable String credentialId, HttpServletRequest request) {
    OperatorProfile operator = CurrentOperator.require(request);
    passkeys.delete(operator.userId(), operator.publicId(), credentialId, clientIp(request));
    return ResponseEntity.noContent().build();
  }

  private static Registrant registrant(HttpServletRequest request, Authentication authentication) {
    OperatorProfile operator = CurrentOperator.require(request);
    return new Registrant(
        operator.userId(),
        operator.publicId(),
        CurrentOperator.factors(authentication).contains(CurrentOperator.PASSKEY));
  }

  private static PublicKeyCredential<AuthenticatorAttestationResponse> credential(JsonNode json) {
    try {
      return WEBAUTHN_JSON.treeToValue(json, REGISTRATION_CREDENTIAL);
    } catch (JacksonException | IllegalArgumentException ex) {
      throw new ApiException(ProblemCode.PASSKEY_INVALID, "패스키 등록 응답의 형식이 올바르지 않습니다.");
    }
  }

  private InetAddress clientIp(HttpServletRequest request) {
    return clientIps
        .resolve(request)
        .orElseThrow(() -> new IllegalStateException("클라이언트 IP를 알 수 없습니다(설정 확인 필요)"));
  }
}
