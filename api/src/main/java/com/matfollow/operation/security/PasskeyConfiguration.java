package com.matfollow.operation.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.security.web.webauthn.api.PublicKeyCredentialRpEntity;
import org.springframework.security.web.webauthn.management.JdbcPublicKeyCredentialUserEntityRepository;
import org.springframework.security.web.webauthn.management.JdbcUserCredentialRepository;
import org.springframework.security.web.webauthn.management.PublicKeyCredentialUserEntityRepository;
import org.springframework.security.web.webauthn.management.UserCredentialRepository;
import org.springframework.security.web.webauthn.management.WebAuthnRelyingPartyOperations;
import org.springframework.security.web.webauthn.management.Webauthn4JRelyingPartyOperations;

/**
 * 패스키(WebAuthn) 신뢰 당사자(결정 기록 0020). 검증은 Spring Security WebAuthn(webauthn4j)이 하고, 저장은 공식 JDBC 저장소가
 * {@code auth.user_entities}·{@code auth.user_credentials}에 한다.
 *
 * <p>Spring Security 기본값을 그대로 쓴다: 증명(attestation) 요청 없음, 검색 가능한 자격 증명(resident key) 필수, 사용자 확인 선호,
 * ES256·EdDSA·RS256, 옵션 유효 5분, 인증 때는 로그인한 운영자의 패스키만 허용.
 */
@Configuration(proxyBeanMethods = false)
class PasskeyConfiguration {

  /** 화면에 보이는 신뢰 당사자 이름. */
  static final String RP_NAME = "맛팔로우";

  @Bean
  PublicKeyCredentialUserEntityRepository passkeyUserEntities(JdbcOperations jdbc) {
    return new JdbcPublicKeyCredentialUserEntityRepository(jdbc);
  }

  @Bean
  UserCredentialRepository passkeyCredentials(JdbcOperations jdbc) {
    return new JdbcUserCredentialRepository(jdbc);
  }

  @Bean
  WebAuthnRelyingPartyOperations passkeyRelyingParty(
      PublicKeyCredentialUserEntityRepository userEntities,
      UserCredentialRepository credentials,
      LoginProperties login) {
    var rp = PublicKeyCredentialRpEntity.builder().id(login.passkey().rpId()).name(RP_NAME).build();
    return new Webauthn4JRelyingPartyOperations(
        userEntities, credentials, rp, login.passkey().allowedOrigins());
  }
}
