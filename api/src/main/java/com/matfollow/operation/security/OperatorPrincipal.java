package com.matfollow.operation.security;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

/**
 * 로그인한 운영자. 세션에 담기므로 회원 번호와 인증 요소만 둔다. 역할·권한은 요청마다 DB에서 읽는다(F-14 3번).
 *
 * <p>{@link #getName()}은 회원 번호({@code users.id})다. Spring Session이 이 값을 {@code
 * auth.spring_session.principal_name}에 적어, 관리자 해제 때 그 사람의 세션을 모두 찾는다(F-14 7번).
 *
 * @param identityId 로그인에 쓴 소셜 계정({@code user_identities.id})
 * @param publicId 공개 회원 번호(활동 기록의 대상 번호)
 * @param idToken 공급자가 준 ID 토큰(scope는 openid뿐이라 sub 외 개인정보를 요청하지 않는다)
 * @param authorities 인증 요소({@code FactorGrantedAuthority})
 */
record OperatorPrincipal(
    UUID userId,
    long identityId,
    String publicId,
    OidcIdToken idToken,
    List<GrantedAuthority> authorities)
    implements OidcUser, Serializable {

  @Serial private static final long serialVersionUID = 1L;

  OperatorPrincipal {
    authorities = List.copyOf(authorities);
  }

  @Override
  public String getName() {
    return userId.toString();
  }

  @Override
  public Map<String, Object> getClaims() {
    return idToken.getClaims();
  }

  @Override
  public Map<String, Object> getAttributes() {
    return idToken.getClaims();
  }

  @Override
  public Collection<? extends GrantedAuthority> getAuthorities() {
    return authorities;
  }

  @Override
  public OidcIdToken getIdToken() {
    return idToken;
  }

  @Override
  public OidcUserInfo getUserInfo() {
    return null;
  }
}
