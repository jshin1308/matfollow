package com.matfollow.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.shared.config.MatfollowProperties.ClientIp.Source;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/** 잘못된 설정이면 앱이 뜨지 않아야 한다(시작 시 검증). */
class MatfollowPropertiesTests {

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties(MatfollowProperties.class)
  static class Config {}

  final ApplicationContextRunner runner =
      new ApplicationContextRunner().withUserConfiguration(Config.class);

  @Test
  void usesSafeDefaults() {
    runner.run(context -> {
      var properties = context.getBean(MatfollowProperties.class);
      assertThat(properties.clientIp().source()).isEqualTo(Source.REMOTE_ADDRESS);
    });
  }

  @Test
  void acceptsValidValues() {
    runner
        .withPropertyValues("matfollow.client-ip.source=cloudfront")
        .run(context -> {
          var properties = context.getBean(MatfollowProperties.class);
          assertThat(properties.clientIp().source()).isEqualTo(Source.CLOUDFRONT);
        });
  }

  @ParameterizedTest
  @ValueSource(strings = {"x-forwarded-for", "firebase-hosting", "load-balancer"})
  void rejectsUnknownClientIpSource(String source) {
    // Google Cloud 때의 값이 남아 있으면 앱이 뜨지 않아야 한다(결정 기록 0025).
    runner
        .withPropertyValues("matfollow.client-ip.source=" + source)
        .run(context -> assertThat(context).hasFailed());
  }
}
