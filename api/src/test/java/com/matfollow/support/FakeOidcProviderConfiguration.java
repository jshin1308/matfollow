package com.matfollow.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

/**
 * 시험 앱의 카카오 로그인이 {@link FakeOidcProvider}를 보게 한다. Google 등록은 실제 주소 그대로 두고 값만 채운다(시험은 부르지 않음).
 *
 * <p>운영은 클라이언트 번호·비밀을 환경 변수로 넣는다(배포 가이드 6장). 시험의 값은 가짜 공급자와만 맞는 시험 전용 값이다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class FakeOidcProviderConfiguration {

  private static final String REGISTRATION = "spring.security.oauth2.client.registration.";
  private static final String PROVIDER = "spring.security.oauth2.client.provider.kakao.";

  @Bean(destroyMethod = "close")
  FakeOidcProvider fakeOidcProvider() {
    return new FakeOidcProvider();
  }

  @Bean
  DynamicPropertyRegistrar fakeOidcProviderProperties(FakeOidcProvider provider) {
    return registry -> {
      registry.add(REGISTRATION + "kakao.client-id", () -> FakeOidcProvider.CLIENT_ID);
      registry.add(REGISTRATION + "kakao.client-secret", () -> FakeOidcProvider.CLIENT_SECRET);
      registry.add(PROVIDER + "authorization-uri", () -> provider.issuer() + "/authorize");
      registry.add(PROVIDER + "token-uri", () -> provider.issuer() + "/token");
      registry.add(PROVIDER + "jwk-set-uri", () -> provider.issuer() + "/jwks");
      registry.add("matfollow.login.issuer-uris.kakao", provider::issuer);
      registry.add(REGISTRATION + "google.client-id", () -> "test-google-client");
      registry.add(REGISTRATION + "google.client-secret", () -> "test-google-secret");
    };
  }
}
