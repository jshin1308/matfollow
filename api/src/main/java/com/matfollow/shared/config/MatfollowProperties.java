package com.matfollow.shared.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * 맛팔로우 앱 설정({@code matfollow.*}). 값이 규칙에 맞지 않으면 앱이 시작하지 않는다.
 *
 * <p>외부 HTTP 시간 제한은 Spring Boot 표준 설정 {@code spring.http.clients.*}에 둔다(결정 기록 0013).
 *
 * @param clientIp 클라이언트 IP를 읽는 방법
 * @param observability 로그·추적 설정
 * @param web 화면 설정
 */
@Validated
@ConfigurationProperties("matfollow")
public record MatfollowProperties(
    @Valid @DefaultValue ClientIp clientIp,
    @Valid @DefaultValue Observability observability,
    @Valid @DefaultValue Web web) {

  /**
   * 화면 설정.
   *
   * @param origins 화면의 출처(예: {@code https://www.matfollow.com}). 로그인 없는 쓰기는 이 출처에서 온 요청만 받고(API 명세서
   *     7장), 패스키 허용 출처의 기본값이다.
   */
  public record Web(@NotEmpty @DefaultValue("http://localhost:3000") Set<String> origins) {}

  /**
   * 클라이언트 IP 설정. 요청 제한과 활동 기록이 같은 값을 쓴다(아키텍처 설계서 클라이언트 IP).
   *
   * @param source IP를 읽는 곳. 로컬·시험은 소켓 주소, 배포는 앞단이 붙이는 헤더
   */
  public record ClientIp(@NotNull @DefaultValue("remote-address") Source source) {

    /** 클라이언트 IP를 읽는 곳. */
    public enum Source {
      /** 소켓의 상대 주소(로컬·시험). */
      REMOTE_ADDRESS,
      /** Firebase Hosting이 붙이는 {@code X-Fah-Client-Ip}(최소 비용안). */
      FIREBASE_HOSTING,
      /** 부하 분산기가 붙이는 {@code X-Forwarded-For}의 끝에서 두 번째 값(필요 비용안). */
      LOAD_BALANCER
    }
  }

  /**
   * 로그·추적 설정.
   *
   * @param gcpProjectId 로그를 Cloud Trace와 잇는 데 쓰는 Google Cloud 프로젝트 ID. 비우면 잇지 않는다.
   */
  public record Observability(
      @NotNull @Pattern(regexp = "|[a-z][a-z0-9-]{4,28}[a-z0-9]") @DefaultValue("")
          String gcpProjectId) {}
}
