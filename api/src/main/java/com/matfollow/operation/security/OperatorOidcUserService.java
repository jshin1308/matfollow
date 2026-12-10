package com.matfollow.operation.security;

import com.matfollow.operation.application.InvitationService;
import com.matfollow.operation.application.OperatorAccountService;
import com.matfollow.operation.persistence.OperatorIdentityRow;
import com.matfollow.shared.web.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.net.InetAddress;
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
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 검증을 마친 ID 토큰의 {@code (공급자, sub)}로 등록된 운영자를 찾는다(F-14 2번). 없으면 거부하고 아무 행도 만들지 않는다(FR-AUTH-01,
 * POL-ACCT-07). 예외는 초대 링크를 거쳐 온 계정이다(결정 기록 0022).
 *
 * <p>ID 토큰의 서명·발급자·대상·만료·nonce는 Spring Security({@code
 * OidcAuthorizationCodeAuthenticationProvider})가 이 서비스를 부르기 전에 확인한다. scope가 openid뿐이라 UserInfo 끝점은
 * 부르지 않는다.
 */
class OperatorOidcUserService implements OAuth2UserService<OidcUserRequest, OidcUser> {

  /** 운영자 로그인에 여는 공급자. 등록 이름이 곧 {@code user_identities.provider}다. */
  static final Set<String> PROVIDERS = Set.of("kakao", "google");

  static final String NOT_REGISTERED = "operator_not_registered";

  static final String INVITATION_INVALID = "invitation_invalid";

  private static final Logger log = LoggerFactory.getLogger(OperatorOidcUserService.class);

  private final OperatorAccountService accounts;
  private final InvitationService invitations;
  private final ClientIpResolver clientIps;

  OperatorOidcUserService(
      OperatorAccountService accounts, InvitationService invitations, ClientIpResolver clientIps) {
    this.accounts = accounts;
    this.invitations = invitations;
    this.clientIps = clientIps;
  }

  @Override
  public OidcUser loadUser(OidcUserRequest request) {
    String provider = request.getClientRegistration().getRegistrationId();
    String subject = request.getIdToken().getSubject();
    if (!PROVIDERS.contains(provider) || subject == null || subject.isBlank()) {
      throw notRegistered(provider);
    }
    var identity =
        accounts
            .findLoginIdentity(provider, subject)
            .orElseGet(() -> acceptInvitation(provider, subject));
    return new OperatorPrincipal(
        identity.userId(),
        identity.identityId(),
        identity.publicId(),
        request.getIdToken(),
        List.of(
            FactorGrantedAuthority.fromAuthority(
                FactorGrantedAuthority.AUTHORIZATION_CODE_AUTHORITY)));
  }

  /**
   * 등록되지 않은 계정이 초대 링크를 거쳐 왔으면 초대를 받아들여 운영자로 등록한다(결정 기록 0022). 초대는 세션에 번호로만 있고, 받아들일 때 DB에서 다시 확인한다.
   * 쓸 수 없는 초대면 아무 행도 만들지 않는다.
   */
  private OperatorIdentityRow acceptInvitation(String provider, String subject) {
    ServletRequestAttributes attributes =
        (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
    HttpServletRequest request = attributes.getRequest();
    HttpSession session = request.getSession(false);
    Object invitationId =
        (session != null) ? session.getAttribute(InvitationService.SESSION_ATTRIBUTE) : null;
    if (!(invitationId instanceof Long id)) {
      throw notRegistered(provider);
    }
    session.removeAttribute(InvitationService.SESSION_ATTRIBUTE);
    InetAddress clientIp =
        clientIps
            .resolve(request)
            .orElseThrow(() -> new IllegalStateException("클라이언트 IP를 알 수 없습니다(설정 확인 필요)"));
    return invitations
        .accept(id, provider, subject, clientIp)
        .orElseThrow(() -> {
          log.info("쓸 수 없는 초대로 운영자 등록을 거부했습니다: invitation={}", id);
          return new OAuth2AuthenticationException(
              new OAuth2Error(INVITATION_INVALID), "쓸 수 없는 초대입니다");
        });
  }

  private static OAuth2AuthenticationException notRegistered(String provider) {
    // 공급자의 사용자 번호(sub)는 개인 식별 값이라 로그에 남기지 않는다.
    log.info("등록되지 않은 계정의 운영자 로그인을 거부했습니다: provider={}", provider);
    return new OAuth2AuthenticationException(new OAuth2Error(NOT_REGISTERED), "등록된 운영자가 아닙니다");
  }
}
