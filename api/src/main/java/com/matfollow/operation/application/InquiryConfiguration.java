package com.matfollow.operation.application;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 개인정보 요청 본인 확인 토큰의 서명 키를 정한다(F-12). */
@Configuration(proxyBeanMethods = false)
class InquiryConfiguration {

  private static final Logger log = LoggerFactory.getLogger(InquiryConfiguration.class);

  @Bean
  PrivacyTokens privacyTokens(InquiryProperties properties) {
    String key = properties.tokenKey();
    if (key == null || key.isBlank()) {
      // 로컬·시험용. 다시 시작하면 이전에 보낸 확인 링크는 쓸 수 없다. 배포 프로필은 키가 없으면 시작하지 않는다(application-prod.yml).
      byte[] random = new byte[32];
      new SecureRandom().nextBytes(random);
      key = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
      log.warn("matfollow.inquiry.token-key가 없어 임시 키를 만들었습니다. 배포에서는 꼭 넣으세요.");
    }
    return new PrivacyTokens(key, Clock.systemUTC());
  }
}
