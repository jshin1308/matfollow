package com.matfollow.content;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 콘텐츠 주소 해석(FR-FIND-02, FR-ADMIN-06). 플랫폼별 규칙은 코드와 시험에 둔다(데이터베이스 설계서 platforms). Phase 1은 YouTube만
 * 받는다: {@code watch?v=}, {@code youtu.be/}, {@code /shorts/}, {@code /live/}, {@code /embed/}와
 * {@code m.}·{@code music.} 주소. 허용한 호스트가 아니면 해석하지 않으므로 서버가 다른 사이트로 요청을 보낼 일이 없다(FR-FIND-04). 이 클래스는
 * 네트워크를 쓰지 않는다.
 */
public final class VideoLinks {

  /** YouTube 영상 번호: 11자 base64url. */
  private static final Pattern YOUTUBE_ID = Pattern.compile("^[A-Za-z0-9_-]{11}$");

  private static final Set<String> YOUTUBE_HOSTS =
      Set.of(
          "youtube.com",
          "www.youtube.com",
          "m.youtube.com",
          "music.youtube.com",
          "youtube-nocookie.com",
          "www.youtube-nocookie.com");

  private static final Set<String> PATH_PREFIXES = Set.of("shorts", "live", "embed", "v");

  private VideoLinks() {}

  /**
   * 해석한 콘텐츠.
   *
   * @param platformCode 플랫폼 코드({@code youtube})
   * @param externalId 플랫폼의 콘텐츠 번호
   * @param url 정규화한 주소(같은 영상이면 같은 값)
   */
  public record VideoLink(String platformCode, String externalId, String url) {}

  /** 주소를 해석한다. 지원하지 않는 형식이면 비어 있다. */
  public static Optional<VideoLink> parse(@Nullable String raw) {
    if (raw == null || raw.isBlank() || raw.length() > 500) {
      return Optional.empty();
    }
    String value = raw.strip();
    if (!value.contains("://")) {
      value = "https://" + value;
    }
    URI uri;
    try {
      uri = new URI(value);
    } catch (URISyntaxException ex) {
      return Optional.empty();
    }
    String scheme = uri.getScheme();
    String host = uri.getHost();
    if (scheme == null
        || !(scheme.equalsIgnoreCase("https") || scheme.equalsIgnoreCase("http"))
        || host == null
        || uri.getUserInfo() != null
        || (uri.getPort() != -1 && uri.getPort() != 443 && uri.getPort() != 80)) {
      return Optional.empty();
    }
    host = host.toLowerCase(Locale.ROOT);
    String path = uri.getRawPath() == null ? "" : uri.getRawPath();
    String id = null;
    if (host.equals("youtu.be")) {
      id = firstSegment(path);
    } else if (YOUTUBE_HOSTS.contains(host)) {
      String[] segments = path.replaceFirst("^/", "").split("/");
      if (segments.length >= 1 && segments[0].equals("watch")) {
        id = queryValue(uri.getRawQuery(), "v");
      } else if (segments.length >= 2 && PATH_PREFIXES.contains(segments[0])) {
        id = segments[1];
      }
    }
    if (id == null || !YOUTUBE_ID.matcher(id).matches()) {
      return Optional.empty();
    }
    return Optional.of(new VideoLink("youtube", id, "https://www.youtube.com/watch?v=" + id));
  }

  private static @Nullable String firstSegment(String path) {
    String trimmed = path.replaceFirst("^/", "");
    int slash = trimmed.indexOf('/');
    return slash < 0 ? trimmed : trimmed.substring(0, slash);
  }

  private static @Nullable String queryValue(@Nullable String query, String name) {
    if (query == null) {
      return null;
    }
    for (String pair : query.split("&")) {
      int eq = pair.indexOf('=');
      if (eq > 0 && pair.substring(0, eq).equals(name)) {
        return pair.substring(eq + 1);
      }
    }
    return null;
  }
}
