package com.matfollow.content;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** YouTube 주소 해석(FR-FIND-02). 지원하는 모든 형식에서 같은 영상 번호를 얻는다. */
class VideoLinksTests {

  @ParameterizedTest
  @ValueSource(
      strings = {
        "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
        "https://youtube.com/watch?v=dQw4w9WgXcQ&t=90s",
        "http://m.youtube.com/watch?feature=share&v=dQw4w9WgXcQ",
        "https://youtu.be/dQw4w9WgXcQ?si=abc&t=42",
        "https://www.youtube.com/shorts/dQw4w9WgXcQ",
        "https://www.youtube.com/live/dQw4w9WgXcQ?feature=share",
        "https://www.youtube.com/embed/dQw4w9WgXcQ",
        "https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ",
        "https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=PL123",
        "  youtu.be/dQw4w9WgXcQ  ",
      })
  void readsTheSameVideoFromEverySupportedForm(String url) {
    assertThat(VideoLinks.parse(url))
        .hasValueSatisfying(link -> {
          assertThat(link.platformCode()).isEqualTo("youtube");
          assertThat(link.externalId()).isEqualTo("dQw4w9WgXcQ");
          assertThat(link.url()).isEqualTo("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        });
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "https://www.youtube.com/watch?v=short",
        "https://www.youtube.com/@channel",
        "https://evil.example/watch?v=dQw4w9WgXcQ",
        "https://youtube.com.evil.example/watch?v=dQw4w9WgXcQ",
        "javascript:alert(1)",
        "ftp://youtu.be/dQw4w9WgXcQ",
        "https://user@youtu.be/dQw4w9WgXcQ",
        "",
        "not a url",
      })
  void rejectsEverythingElse(String url) {
    assertThat(VideoLinks.parse(url)).isEmpty();
  }
}
