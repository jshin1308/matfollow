package com.matfollow.operation.application;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.OptionalLong;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * 개인정보 요청 본인 확인 토큰(설계 문서 F-12). {@code 문의번호.만료초.HMAC-SHA256}을 Base64URL로 쓴다. 서버가 서명하므로 DB에 저장하지
 * 않는다. 키는 배포에서 Parameter Store의 값으로 넣는다({@code MATFOLLOW_INQUIRY_TOKEN_KEY}).
 */
public final class PrivacyTokens {

  static final Duration LIFETIME = Duration.ofHours(24);

  private final byte[] key;
  private final Clock clock;

  public PrivacyTokens(String key, Clock clock) {
    if (key.getBytes(StandardCharsets.UTF_8).length < 32) {
      throw new IllegalArgumentException("개인정보 확인 토큰 키는 32바이트 이상이어야 합니다.");
    }
    this.key = key.getBytes(StandardCharsets.UTF_8);
    this.clock = clock;
  }

  public String issue(long inquiryId) {
    String body = inquiryId + "." + Instant.now(clock).plus(LIFETIME).getEpochSecond();
    return body + "." + sign(body);
  }

  /** 서명이 맞고 만료 전이면 문의 번호. */
  public OptionalLong verify(String token) {
    String[] parts = token.split("\\.");
    if (parts.length != 3) {
      return OptionalLong.empty();
    }
    String body = parts[0] + "." + parts[1];
    byte[] expected = sign(body).getBytes(StandardCharsets.US_ASCII);
    if (!MessageDigest.isEqual(expected, parts[2].getBytes(StandardCharsets.US_ASCII))) {
      return OptionalLong.empty();
    }
    try {
      long id = Long.parseLong(parts[0]);
      long expires = Long.parseLong(parts[1]);
      return Instant.now(clock).getEpochSecond() <= expires
          ? OptionalLong.of(id)
          : OptionalLong.empty();
    } catch (NumberFormatException ex) {
      return OptionalLong.empty();
    }
  }

  private String sign(String body) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(key, "HmacSHA256"));
      return Base64.getUrlEncoder()
          .withoutPadding()
          .encodeToString(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException ex) {
      throw new IllegalStateException(ex);
    }
  }
}
