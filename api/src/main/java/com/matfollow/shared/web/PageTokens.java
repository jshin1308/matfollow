package com.matfollow.shared.web;

import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;

/**
 * 키셋 쪽 나누기의 {@code pageToken}(API 명세서 4.2, Google AIP-158). 토큰은 "요청 조건 + 마지막 행의 정렬 키"를
 * HMAC-SHA256으로 서명한 값이라 화면이 고치거나 다른 조건에 쓸 수 없다. 오프셋을 쓰지 않아 새 행이 끼어도 중복·누락이 없다.
 *
 * <p>서명 키는 프로세스가 시작할 때 무작위로 만든다. 서버를 다시 띄우면 이전 토큰은 400 {@code INVALID_PAGE_TOKEN}이 되고 화면은 첫 쪽부터 다시
 * 읽는다. 토큰을 오래 들고 있을 일이 없어 키를 저장·배포하지 않는다.
 */
public final class PageTokens {

  /** 기본 쪽 크기. */
  public static final int DEFAULT_PAGE_SIZE = 20;

  /** 최대 쪽 크기. 더 크면 이 값으로 맞춘다. */
  public static final int MAX_PAGE_SIZE = 100;

  private static final byte[] KEY = new byte[32];
  private static final char SEPARATOR = '\u001f';
  private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

  static {
    new SecureRandom().nextBytes(KEY);
  }

  private PageTokens() {}

  /** {@code pageSize}를 정한다: 비었거나 0이면 기본값, 음수면 400, 최대값보다 크면 최대값. */
  public static int pageSize(@Nullable Integer requested) {
    if (requested == null || requested == 0) {
      return DEFAULT_PAGE_SIZE;
    }
    if (requested < 0) {
      throw new ApiException(ProblemCode.VALIDATION_FAILED, "pageSize는 0 이상이어야 합니다.");
    }
    return Math.min(requested, MAX_PAGE_SIZE);
  }

  /**
   * 다음 쪽 토큰을 만든다.
   *
   * @param scope 요청 조건(검색어·필터·정렬)을 이어 붙인 글자. 같은 조건에서만 토큰을 받는다
   * @param key 마지막 행의 정렬 키
   */
  public static String encode(String scope, List<String> key) {
    String payload = String.join(String.valueOf(SEPARATOR), key);
    byte[] body = payload.getBytes(StandardCharsets.UTF_8);
    return ENCODER.encodeToString(body) + "." + ENCODER.encodeToString(sign(scope, body));
  }

  /** 토큰을 읽는다. 비었으면 null(첫 쪽), 서명이 맞지 않거나 조건이 다르면 400 {@code INVALID_PAGE_TOKEN}. */
  public static @Nullable List<String> decode(@Nullable String token, String scope) {
    if (token == null || token.isEmpty()) {
      return null;
    }
    try {
      int dot = token.indexOf('.');
      byte[] body = Base64.getUrlDecoder().decode(token.substring(0, dot));
      byte[] signature = Base64.getUrlDecoder().decode(token.substring(dot + 1));
      if (MessageDigest.isEqual(signature, sign(scope, body))) {
        return Arrays.asList(
            new String(body, StandardCharsets.UTF_8).split(String.valueOf(SEPARATOR), -1));
      }
    } catch (IllegalArgumentException | IndexOutOfBoundsException malformed) {
      // 아래에서 같은 오류로 답한다.
    }
    throw new ApiException(ProblemCode.INVALID_PAGE_TOKEN, "pageToken이 올바르지 않습니다. 첫 쪽부터 다시 읽으세요.");
  }

  private static byte[] sign(String scope, byte[] body) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(KEY, "HmacSHA256"));
      mac.update(scope.getBytes(StandardCharsets.UTF_8));
      mac.update((byte) 0);
      return mac.doFinal(body);
    } catch (GeneralSecurityException ex) {
      throw new IllegalStateException(ex);
    }
  }
}
