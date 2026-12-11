package com.matfollow.shared.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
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
 * @param web 화면 설정
 */
@Validated
@ConfigurationProperties("matfollow")
public record MatfollowProperties(
    @Valid @DefaultValue ClientIp clientIp, @Valid @DefaultValue Web web) {

  /**
   * 화면 설정.
   *
   * @param origins 화면의 출처(예: {@code https://www.matfollow.com}). 로그인 없는 쓰기는 이 출처에서 온 요청만 받고(API 명세서
   *     7장), 패스키 허용 출처의 기본값이다.
   * @param publicWritesPerMinute 로그인 없는 쓰기(제보·문의, 본인 확인, 행동 로그, 화면 오류)를 IP 하나가 1분에 보낼 수 있는 수(F-11
   *     2단계)
   */
  public record Web(
      @NotEmpty @DefaultValue("http://localhost:3000") Set<String> origins,
      @Min(1) @DefaultValue("30") int publicWritesPerMinute) {}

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
      /** CloudFront가 붙이는 {@code CloudFront-Viewer-Address}의 IP(배포, 결정 기록 0005). */
      CLOUDFRONT
    }
  }
}
