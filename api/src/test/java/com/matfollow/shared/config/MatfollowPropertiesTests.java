package com.matfollow.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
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
      assertThat(properties.http().connectTimeout()).isEqualTo(Duration.ofSeconds(2));
      assertThat(properties.http().readTimeout()).isEqualTo(Duration.ofSeconds(5));
      assertThat(properties.observability().gcpProjectId()).isEmpty();
    });
  }

  @Test
  void acceptsValidValues() {
    runner
        .withPropertyValues(
            "matfollow.http.connect-timeout=500ms",
            "matfollow.http.read-timeout=10s",
            "matfollow.observability.gcp-project-id=matfollow-prod")
        .run(context -> {
          var properties = context.getBean(MatfollowProperties.class);
          assertThat(properties.http().connectTimeout()).isEqualTo(Duration.ofMillis(500));
          assertThat(properties.observability().gcpProjectId()).isEqualTo("matfollow-prod");
        });
  }

  @Test
  void rejectsZeroTimeout() {
    runner
        .withPropertyValues("matfollow.http.connect-timeout=0s")
        .run(context -> assertThat(context).hasFailed());
  }

  @Test
  void rejectsTimeoutLongerThanThirtySeconds() {
    runner
        .withPropertyValues("matfollow.http.read-timeout=31s")
        .run(context -> assertThat(context).hasFailed());
  }

  @Test
  void rejectsMalformedProjectId() {
    runner
        .withPropertyValues("matfollow.observability.gcp-project-id=Bad_Project!")
        .run(context -> assertThat(context).hasFailed());
  }
}
