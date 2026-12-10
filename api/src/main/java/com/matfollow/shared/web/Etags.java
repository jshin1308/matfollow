package com.matfollow.shared.web;

import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.StringJoiner;
import org.jspecify.annotations.Nullable;

/**
 * 관리자 수정의 낙관적 잠금(API 명세서 5장, RFC 9110 13.1.1). ETag는 기준 행의 번호와 {@code updated_at}으로 만든 강한 검증자이고,
 * 쓰기는 {@code If-Match}로 같은 값을 보내야 한다.
 */
public final class Etags {

  private Etags() {}

  /** 강한 ETag({@code "…"}). 같은 값이면 같은 ETag다. */
  public static String of(Object... parts) {
    var joined = new StringJoiner("|");
    for (Object part : parts) {
      joined.add(String.valueOf(part));
    }
    try {
      byte[] hash =
          MessageDigest.getInstance("SHA-256")
              .digest(joined.toString().getBytes(StandardCharsets.UTF_8));
      return "\""
          + Base64.getUrlEncoder().withoutPadding().encodeToString(hash).substring(0, 22)
          + "\"";
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException(ex);
    }
  }

  /**
   * {@code If-Match}가 지금 ETag와 맞는지 본다. 없으면 428 {@code PRECONDITION_REQUIRED}, 맞지 않으면 412 {@code
   * PRECONDITION_FAILED}. 강한 비교라 약한 ETag({@code W/"…"})는 맞지 않는다. {@code *}는 자원이 있으면 맞다.
   */
  public static void requireMatch(@Nullable String ifMatch, String current) {
    if (ifMatch == null || ifMatch.isBlank()) {
      throw new ApiException(
          ProblemCode.PRECONDITION_REQUIRED, "If-Match 헤더에 마지막으로 읽은 ETag를 넣어 보내세요.");
    }
    for (String candidate : ifMatch.split(",")) {
      String tag = candidate.trim();
      if (tag.equals("*") || tag.equals(current)) {
        return;
      }
    }
    throw new ApiException(ProblemCode.PRECONDITION_FAILED, "다른 사람이 먼저 고쳤습니다. 다시 읽은 뒤 고치세요.");
  }
}
