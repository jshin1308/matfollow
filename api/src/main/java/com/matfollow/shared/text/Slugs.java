package com.matfollow.shared.text;

import java.text.Normalizer;
import java.util.Locale;

/**
 * 공개 주소의 이름 부분({@code /p/{publicId}/{slug}}, FR-SEO-02). 한글 등 글자와 숫자는 그대로 두고(주소창에 읽히는 이름), 나머지 기호와
 * 공백은 {@code -} 하나로 바꾼다. 가게는 공개 번호로 찾으므로 이름이 겹쳐도 된다. 이름이 바뀌면 slug도 바뀌고 옛 주소는 301로 넘긴다.
 */
public final class Slugs {

  private Slugs() {}

  /**
   * 이름으로 slug를 만든다.
   *
   * @param name 이름
   * @param max 최대 길이
   * @return 1자 이상. 글자가 하나도 없으면 {@code "-"}
   */
  public static String of(String name, int max) {
    String normalized = Normalizer.normalize(name, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    var slug = new StringBuilder();
    boolean dash = false;
    for (int i = 0; i < normalized.length(); ) {
      int codePoint = normalized.codePointAt(i);
      i += Character.charCount(codePoint);
      if (Character.isLetterOrDigit(codePoint)) {
        if (dash && !slug.isEmpty()) {
          slug.append('-');
        }
        dash = false;
        if (slug.length() + Character.charCount(codePoint) > max) {
          break;
        }
        slug.appendCodePoint(codePoint);
      } else {
        dash = true;
      }
    }
    return slug.isEmpty() ? "-" : slug.toString();
  }
}
