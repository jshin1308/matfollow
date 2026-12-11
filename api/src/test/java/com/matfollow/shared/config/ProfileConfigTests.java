package com.matfollow.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/**
 * 배포 프로필(prod)은 Spring Boot 내장 ECS 형식으로 로그를 쓰고, 네트워크 공간을 함께 쓰는 웹 컨테이너만 부르는 주소(127.0.0.1)에서만 받는다(결정
 * 기록 0005).
 */
class ProfileConfigTests {

  PropertySource<?> load(String profile) throws IOException {
    var resource = new ClassPathResource("application-" + profile + ".yml");
    return new YamlPropertySourceLoader().load(profile, resource).getFirst();
  }

  @ParameterizedTest
  @ValueSource(strings = {"prod"})
  void deployProfilesUseEcsLogsAndLoopbackOnly(String profile) throws IOException {
    var source = load(profile);

    assertThat(String.valueOf(source.getProperty("logging.structured.format.console")))
        .isEqualTo("ecs");
    assertThat(String.valueOf(source.getProperty("logging.structured.ecs.service.environment")))
        .isEqualTo(profile);
    assertThat(source.getProperty("server.address")).isEqualTo("127.0.0.1");
    assertThat(String.valueOf(source.getProperty("matfollow.client-ip.source")))
        .isEqualTo("cloudfront");
    // API 문서는 CI와 로컬에서만 만든다. 배포본은 /v3/api-docs를 열지 않는다.
    assertThat(String.valueOf(source.getProperty("springdoc.api-docs.enabled"))).isEqualTo("false");
  }

  @ParameterizedTest
  @ValueSource(strings = {"prod"})
  void deployedApiDoesNotMigrateOnStartup(String profile) throws IOException {
    // 마이그레이션은 배포할 때 따로 실행한다(배포 가이드 7장, 결정 기록 0017). 실행 역할은 표를 만들 권한도 없다.
    assertThat(String.valueOf(load(profile).getProperty("spring.flyway.enabled")))
        .isEqualTo("false");
  }

  @ParameterizedTest
  @ValueSource(strings = {"prod"})
  void deployedApiSendsRealMailAndNeedsATokenKey(String profile) throws IOException {
    var source = load(profile);
    // 배포는 SES로 보내고, 본인 확인 토큰 키는 기본값 없이 환경 변수에서만 받는다(결정 기록 0033).
    assertThat(String.valueOf(source.getProperty("matfollow.mail.provider"))).isEqualTo("ses");
    assertThat(String.valueOf(source.getProperty("matfollow.inquiry.token-key")))
        .isEqualTo("${MATFOLLOW_INQUIRY_TOKEN_KEY}");
  }
}
