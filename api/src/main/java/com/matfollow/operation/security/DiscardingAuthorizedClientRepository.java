package com.matfollow.operation.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;

/**
 * 로그인 뒤 공급자의 접근 토큰을 저장하지 않는다. 운영자 로그인은 본인 확인에만 공급자를 쓰고 공급자 API를 부르지 않으므로, 쓰지 않을 토큰을 메모리·세션에 남기지
 * 않는다(개인정보 최소 수집). 기본값({@code InMemoryOAuth2AuthorizedClientService})은 인스턴스 메모리에 쌓는다.
 */
class DiscardingAuthorizedClientRepository implements OAuth2AuthorizedClientRepository {

  @Override
  public <T extends OAuth2AuthorizedClient> T loadAuthorizedClient(
      String clientRegistrationId, Authentication principal, HttpServletRequest request) {
    return null;
  }

  @Override
  public void saveAuthorizedClient(
      OAuth2AuthorizedClient authorizedClient,
      Authentication principal,
      HttpServletRequest request,
      HttpServletResponse response) {}

  @Override
  public void removeAuthorizedClient(
      String clientRegistrationId,
      Authentication principal,
      HttpServletRequest request,
      HttpServletResponse response) {}
}
