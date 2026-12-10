package com.matfollow.shared.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.Duration;
import org.hibernate.validator.constraints.time.DurationMax;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * 맛팔로우 앱 설정({@code matfollow.*}). 값이 규칙에 맞지 않으면 앱이 시작하지 않는다.
 *
 * @param http 외부 HTTP 호출 설정
 * @param observability 로그·추적 설정
 */
@Validated
@ConfigurationProperties("matfollow")
public record MatfollowProperties(
    @Valid @DefaultValue Http http, @Valid @DefaultValue Observability observability) {

  /**
   * 외부 HTTP 호출의 시간 제한. 느린 외부 서비스가 요청 스레드를 붙잡지 않도록 짧게 둔다.
   *
   * @param connectTimeout 연결 시간 제한(기본 2초)
   * @param readTimeout 응답 읽기 시간 제한(기본 5초)
   */
  public record Http(
      @NotNull @DurationMin(millis = 1) @DurationMax(seconds = 30) @DefaultValue("2s")
          Duration connectTimeout,
      @NotNull @DurationMin(millis = 1) @DurationMax(seconds = 30) @DefaultValue("5s")
          Duration readTimeout) {}

  /**
   * 로그·추적 설정.
   *
   * @param gcpProjectId 로그를 Cloud Trace와 잇는 데 쓰는 Google Cloud 프로젝트 ID. 비우면 잇지 않는다.
   */
  public record Observability(
      @NotNull @Pattern(regexp = "|[a-z][a-z0-9-]{4,28}[a-z0-9]") @DefaultValue("")
          String gcpProjectId) {}
}
