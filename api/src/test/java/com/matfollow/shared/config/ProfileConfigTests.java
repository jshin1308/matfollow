package com.matfollow.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.shared.logging.CloudLoggingJsonFormatter;
import java.io.IOException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/** 배포 프로필(preview·prod)은 Cloud Logging 형식으로 쓰고 사이드카 주소(127.0.0.1)에서만 받는다(결정 기록 0005). */
class ProfileConfigTests {

  PropertySource<?> load(String profile) throws IOException {
    var resource = new ClassPathResource("application-" + profile + ".yml");
    return new YamlPropertySourceLoader().load(profile, resource).getFirst();
  }

  @ParameterizedTest
  @ValueSource(strings = {"preview", "prod"})
  void deployProfilesUseCloudLoggingAndLoopbackOnly(String profile) throws IOException {
    var source = load(profile);

    assertThat(String.valueOf(source.getProperty("logging.structured.format.console")))
        .isEqualTo(CloudLoggingJsonFormatter.class.getName());
    assertThat(source.getProperty("server.address")).isEqualTo("127.0.0.1");
    assertThat(String.valueOf(source.getProperty("matfollow.observability.gcp-project-id")))
        .isEqualTo("${GOOGLE_CLOUD_PROJECT:}");
    assertThat(String.valueOf(source.getProperty("matfollow.client-ip.source")))
        .isEqualTo("firebase-hosting");
    // API 문서는 CI와 로컬에서만 만든다. 배포본은 /v3/api-docs를 열지 않는다.
    assertThat(String.valueOf(source.getProperty("springdoc.api-docs.enabled"))).isEqualTo("false");
  }

  @ParameterizedTest
  @ValueSource(strings = {"preview", "prod"})
  void deployedApiDoesNotMigrateOnStartup(String profile) throws IOException {
    // 마이그레이션은 migrate Job만 한다(배포 가이드 7.2, 결정 기록 0017). 실행 역할은 표를 만들 권한도 없다.
    assertThat(String.valueOf(load(profile).getProperty("spring.flyway.enabled")))
        .isEqualTo("false");
  }
}
