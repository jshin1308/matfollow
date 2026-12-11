package com.matfollow.place.application;

import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 가게 외부 링크의 서비스별 허용 주소(FR-ADMIN-15, POL-PLACE-02). 링크는 https만, 서비스마다 정한 도메인(과 그 하위 도메인)만 받는다. 공식
 * 누리집({@code website})은 https면 어느 도메인이든 받는다. 종류({@code kind})는 서비스로 정해진다.
 */
final class PlaceLinkRules {

  record Rule(String kind, Set<String> domains) {}

  static final Map<String, Rule> RULES =
      Map.of(
          "kakao_map", new Rule("map", Set.of("map.kakao.com", "kko.to")),
          "naver_map", new Rule("map", Set.of("map.naver.com", "naver.me", "place.naver.com")),
          "google_maps",
              new Rule("map", Set.of("google.com", "maps.google.com", "maps.app.goo.gl")),
          "naver_booking", new Rule("booking", Set.of("booking.naver.com")),
          "catchtable", new Rule("booking", Set.of("catchtable.co.kr")),
          "baemin", new Rule("delivery", Set.of("baemin.com", "baemin.me")),
          "coupangeats", new Rule("delivery", Set.of("coupangeats.com")),
          "website", new Rule("official", Set.of()),
          "instagram", new Rule("sns", Set.of("instagram.com")));

  private PlaceLinkRules() {}

  /** 서비스와 주소를 확인하고 종류를 돌려준다. 맞지 않으면 400 {@code VALIDATION_FAILED}. */
  static String kindOf(String service, String url) {
    Rule rule = RULES.get(service);
    if (rule == null) {
      throw invalid("지원하지 않는 링크 서비스입니다: " + service);
    }
    URI uri;
    try {
      uri = new URI(url);
    } catch (URISyntaxException ex) {
      throw invalid("링크 주소 형식이 올바르지 않습니다.");
    }
    String host = uri.getHost();
    if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null || uri.getUserInfo() != null) {
      throw invalid("링크는 https 주소여야 합니다.");
    }
    if (!rule.domains().isEmpty() && !matches(host.toLowerCase(Locale.ROOT), rule.domains())) {
      throw invalid(service + " 링크는 " + String.join(", ", rule.domains()) + " 주소만 받습니다.");
    }
    if ("google_maps".equals(service)
        && host.toLowerCase(Locale.ROOT).endsWith("google.com")
        && !host.toLowerCase(Locale.ROOT).startsWith("maps.")
        && (uri.getPath() == null || !uri.getPath().startsWith("/maps"))) {
      throw invalid("Google 지도 링크는 /maps 주소여야 합니다.");
    }
    return rule.kind();
  }

  private static boolean matches(String host, Set<String> domains) {
    return domains.stream().anyMatch(d -> host.equals(d) || host.endsWith("." + d));
  }

  private static ApiException invalid(String detail) {
    return new ApiException(ProblemCode.VALIDATION_FAILED, detail);
  }
}
