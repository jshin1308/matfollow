package com.matfollow.operation.security;

import com.matfollow.operation.application.OperatorAccountService;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

/**
 * 검증을 마친 ID 토큰의 {@code (공급자, sub)}로 등록된 운영자를 찾는다(F-14 2번). 없으면 거부하고 아무 행도 만들지 않는다(FR-AUTH-01,
 * POL-ACCT-07).
 *
 * <p>ID 토큰의 서명·발급자·대상·만료·nonce는 Spring Security({@code
 * OidcAuthorizationCodeAuthenticationProvider})가 이 서비스를 부르기 전에 확인한다. scope가 openid뿐이라 UserInfo 끝점은
 * 부르지 않는다.
 */
class OperatorOidcUserService implements OAuth2UserService<OidcUserRequest, OidcUser> {

  /** 운영자 로그인에 여는 공급자. 등록 이름이 곧 {@code user_identities.provider}다. */
  static final Set<String> PROVIDERS = Set.of("kakao", "google");

  static final String NOT_REGISTERED = "operator_not_registered";

  private static final Logger log = LoggerFactory.getLogger(OperatorOidcUserService.class);

  private final OperatorAccountService accounts;

  OperatorOidcUserService(OperatorAccountService accounts) {
    this.accounts = accounts;
  }

  @Override
  public OidcUser loadUser(OidcUserRequest request) {
    String provider = request.getClientRegistration().getRegistrationId();
    String subject = request.getIdToken().getSubject();
    if (!PROVIDERS.contains(provider) || subject == null || subject.isBlank()) {
      throw notRegistered(provider);
    }
    var identity =
        accounts.findLoginIdentity(provider, subject).orElseThrow(() -> notRegistered(provider));
    return new OperatorPrincipal(
        identity.userId(),
        identity.identityId(),
        identity.publicId(),
        request.getIdToken(),
        List.of(
            FactorGrantedAuthority.fromAuthority(
                FactorGrantedAuthority.AUTHORIZATION_CODE_AUTHORITY)));
  }

  private static OAuth2AuthenticationException notRegistered(String provider) {
    // 공급자의 사용자 번호(sub)는 개인 식별 값이라 로그에 남기지 않는다.
    log.info("등록되지 않은 계정의 운영자 로그인을 거부했습니다: provider={}", provider);
    return new OAuth2AuthenticationException(new OAuth2Error(NOT_REGISTERED), "등록된 운영자가 아닙니다");
  }
}
