package com.matfollow.operation.security;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * 운영자 로그인 설정({@code matfollow.login.*}, F-14).
 *
 * <p>소셜 로그인 등록(클라이언트 번호·비밀·주소)은 Spring Boot 표준 {@code spring.security.oauth2.client.*}에 둔다.
 *
 * @param absoluteTimeout 로그인한 뒤 세션이 끝나는 시간(POL-AUTH-02 12시간). 유휴 만료 30분은 {@code
 *     spring.session.timeout}
 * @param issuerUris 등록 이름별 OIDC 발급자. ID 토큰의 {@code iss}가 이 값과 같아야 한다. 시작할 때 공급자에 묻지 않으려고(Boot의
 *     {@code issuer-uri}는 시작 시 discovery를 부른다) 여기 적는다. Google은 Spring Security 기본값을 쓴다.
 * @param passkey 패스키(WebAuthn) 신뢰 당사자 설정
 * @param rateLimit 로그인 요청의 IP별 제한(TC-AUTH-012, 결정 기록 0026)
 */
@Validated
@ConfigurationProperties("matfollow.login")
public record LoginProperties(
    @NotNull @DefaultValue("12h") Duration absoluteTimeout,
    @NotNull @DefaultValue Map<String, URI> issuerUris,
    @NotNull @Valid @DefaultValue Passkey passkey,
    @NotNull @Valid @DefaultValue RateLimit rateLimit) {

  /**
   * 패스키 신뢰 당사자(Relying Party). 패스키는 RP ID에 묶여 다른 도메인에서는 쓰이지 않는다(WebAuthn Level 3 5.1.3·5.1.4).
   *
   * @param rpId 등록 가능한 도메인(예: {@code matfollow.com}). 화면 주소의 도메인이거나 그 상위 도메인이어야 한다
   * @param allowedOrigins 브라우저가 서명한 {@code clientDataJSON.origin}으로 받을 화면 주소. 이 밖의 출처(피싱 사이트)는 거부한다
   */
  public record Passkey(
      @NotBlank @DefaultValue("localhost") String rpId,
      @NotEmpty @DefaultValue("http://localhost:3000") Set<String> allowedOrigins) {}

  /**
   * 로그인 요청의 IP별 제한. 소셜 로그인 시작·콜백, 패스키 옵션·인증, 초대 확인을 함께 센다. 정상 로그인 한 번이 4번쯤 쓴다.
   *
   * @param maxRequests 창 하나에서 IP 하나가 보낼 수 있는 로그인 요청 수
   * @param window 창의 길이
   * @param maxKeys 동시에 셀 IP 수의 한도(메모리 상한). 넘치면 새 IP의 로그인 요청을 막는다
   */
  public record RateLimit(
      @Min(1) @DefaultValue("20") int maxRequests,
      @NotNull @DefaultValue("1m") Duration window,
      @Min(1) @DefaultValue("10000") int maxKeys) {}
}
