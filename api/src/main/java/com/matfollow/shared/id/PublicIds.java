package com.matfollow.shared.id;

import java.security.SecureRandom;

/**
 * 공개 번호({@code public_id}, 소문자·숫자 10자 {@code ^[a-z0-9]{10}$}) 만들기(API 명세서 3.3). 36^10(약 3.6×10^15)개
 * 중 보안 난수로 고르므로 번호를 차례로 넣어 보아도 찾기 어렵다. 드물게 겹치면 넣는 쪽이 다시 뽑는다.
 */
public final class PublicIds {

  private static final String ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789";
  private static final int LENGTH = 10;
  private static final SecureRandom RANDOM = new SecureRandom();

  private PublicIds() {}

  /** 새 공개 번호. */
  public static String next() {
    var id = new StringBuilder(LENGTH);
    for (int i = 0; i < LENGTH; i++) {
      id.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
    }
    return id.toString();
  }
}
