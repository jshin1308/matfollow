package com.matfollow.support;

import com.webauthn4j.converter.AttestationObjectConverter;
import com.webauthn4j.converter.AuthenticatorDataConverter;
import com.webauthn4j.converter.util.ObjectConverter;
import com.webauthn4j.data.attestation.AttestationObject;
import com.webauthn4j.data.attestation.authenticator.AAGUID;
import com.webauthn4j.data.attestation.authenticator.AttestedCredentialData;
import com.webauthn4j.data.attestation.authenticator.AuthenticatorData;
import com.webauthn4j.data.attestation.authenticator.EC2COSEKey;
import com.webauthn4j.data.attestation.statement.COSEAlgorithmIdentifier;
import com.webauthn4j.data.attestation.statement.NoneAttestationStatement;
import com.webauthn4j.data.extension.authenticator.RegistrationExtensionAuthenticatorOutput;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 시험용 패스키 인증기. 브라우저의 {@code navigator.credentials.create()/get()}이 서버에 보내는 JSON(WebAuthn Level 3
 * {@code RegistrationResponseJSON}·{@code AuthenticationResponseJSON})을 만든다.
 *
 * <p>증명은 "none"(서버가 {@code attestation: none}을 요청), 키는 ES256(P-256)이다. 서명은 WebAuthn 7.2 절대로 {@code
 * authenticatorData || SHA-256(clientDataJSON)}에 한다. 서버가 쓰는 webauthn4j의 자료형으로 CBOR를 만들어 새 의존성을 더하지
 * 않는다.
 */
public final class FakePasskey {

  private static final ObjectConverter CONVERTER = new ObjectConverter();
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final Base64.Encoder B64URL = Base64.getUrlEncoder().withoutPadding();
  private static final byte FLAG_UP = 0x01;
  private static final byte FLAG_UV = 0x04;
  private static final byte FLAG_AT = 0x40;

  private final KeyPair keyPair;
  private final byte[] credentialId = new byte[32];
  private String origin;
  private byte[] userHandle;
  private long signCount;

  public FakePasskey(String origin) {
    this.origin = origin;
    try {
      var generator = KeyPairGenerator.getInstance("EC");
      generator.initialize(new ECGenParameterSpec("secp256r1"));
      this.keyPair = generator.generateKeyPair();
    } catch (GeneralSecurityException ex) {
      throw new IllegalStateException(ex);
    }
    new SecureRandom().nextBytes(credentialId);
  }

  /** 이 패스키의 번호(base64url). 서버의 {@code credentialId}와 같다. */
  public String id() {
    return B64URL.encodeToString(credentialId);
  }

  /** 브라우저가 보내는 출처를 바꾼다(피싱 사이트에서 쓴 경우를 흉내 낸다). */
  public FakePasskey origin(String origin) {
    this.origin = origin;
    return this;
  }

  /** 등록 옵션({@code PublicKeyCredentialCreationOptionsJSON})에 답하는 등록 응답. */
  public Map<String, Object> register(String creationOptionsJson) {
    JsonNode options = JSON.readTree(creationOptionsJson);
    String rpId = options.path("rp").path("id").asString();
    userHandle = Base64.getUrlDecoder().decode(options.path("user").path("id").asString());
    byte[] clientData = clientData("webauthn.create", options.path("challenge").asString());

    var attested =
        new AttestedCredentialData(
            new AAGUID(new byte[16]),
            credentialId,
            EC2COSEKey.create((ECPublicKey) keyPair.getPublic(), COSEAlgorithmIdentifier.ES256));
    var authenticatorData =
        new AuthenticatorData<RegistrationExtensionAuthenticatorOutput>(
            sha256(rpId.getBytes(StandardCharsets.UTF_8)),
            (byte) (FLAG_UP | FLAG_UV | FLAG_AT),
            signCount,
            attested);
    byte[] attestationObject =
        new AttestationObjectConverter(CONVERTER)
            .convertToBytes(
                new AttestationObject(authenticatorData, new NoneAttestationStatement()));

    var response = new LinkedHashMap<String, Object>();
    response.put("attestationObject", b64(attestationObject));
    response.put("clientDataJSON", b64(clientData));
    response.put("transports", List.of("internal"));
    return credential(response);
  }

  /** 인증 옵션({@code PublicKeyCredentialRequestOptionsJSON})에 답하는 서명. */
  public Map<String, Object> authenticate(String requestOptionsJson) {
    JsonNode options = JSON.readTree(requestOptionsJson);
    String rpId = options.path("rpId").asString();
    byte[] clientData = clientData("webauthn.get", options.path("challenge").asString());
    signCount++;
    byte[] authenticatorData =
        new AuthenticatorDataConverter(CONVERTER)
            .convert(
                new AuthenticatorData<>(
                    sha256(rpId.getBytes(StandardCharsets.UTF_8)),
                    (byte) (FLAG_UP | FLAG_UV),
                    signCount));
    byte[] signed =
        ByteBuffer.allocate(authenticatorData.length + 32)
            .put(authenticatorData)
            .put(sha256(clientData))
            .array();

    var response = new LinkedHashMap<String, Object>();
    response.put("authenticatorData", b64(authenticatorData));
    response.put("clientDataJSON", b64(clientData));
    response.put("signature", b64(sign(signed)));
    response.put("userHandle", b64(userHandle));
    return credential(response);
  }

  private Map<String, Object> credential(Map<String, Object> response) {
    var credential = new LinkedHashMap<String, Object>();
    credential.put("id", id());
    credential.put("rawId", id());
    credential.put("response", response);
    credential.put("type", "public-key");
    credential.put("clientExtensionResults", Map.of());
    credential.put("authenticatorAttachment", "platform");
    return credential;
  }

  private byte[] clientData(String type, String challenge) {
    var clientData = new LinkedHashMap<String, Object>();
    clientData.put("type", type);
    clientData.put("challenge", challenge);
    clientData.put("origin", origin);
    clientData.put("crossOrigin", false);
    return JSON.writeValueAsBytes(clientData);
  }

  private byte[] sign(byte[] data) {
    try {
      var signature = Signature.getInstance("SHA256withECDSA");
      signature.initSign(keyPair.getPrivate());
      signature.update(data);
      return signature.sign();
    } catch (GeneralSecurityException ex) {
      throw new IllegalStateException(ex);
    }
  }

  private static byte[] sha256(byte[] data) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(data);
    } catch (GeneralSecurityException ex) {
      throw new IllegalStateException(ex);
    }
  }

  private static String b64(byte[] bytes) {
    return B64URL.encodeToString(bytes);
  }
}
