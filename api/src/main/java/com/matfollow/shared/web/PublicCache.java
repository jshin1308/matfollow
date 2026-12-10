package com.matfollow.shared.web;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.WebRequest;
import tools.jackson.databind.json.JsonMapper;

/**
 * 공개 읽기 응답의 캐시 규칙(API 명세서 4.3): {@code Cache-Control: public, max-age=0, s-maxage=300}과 강한 ETag.
 *
 * <p>ETag는 응답 JSON의 SHA-256이라 내용이 같으면 같고, 코드 배포로 응답 모양이 바뀌어도 함께 바뀐다. {@code If-None-Match}가 맞으면
 * 304로 본문 없이 답한다.
 */
@Component
public class PublicCache {

  static final CacheControl PUBLIC_READ =
      CacheControl.maxAge(Duration.ZERO).sMaxAge(Duration.ofMinutes(5)).cachePublic();

  private final JsonMapper jsonMapper;

  public PublicCache(JsonMapper jsonMapper) {
    this.jsonMapper = jsonMapper;
  }

  public <T> ResponseEntity<T> respond(T body, WebRequest request) {
    String etag = "\"" + sha256(jsonMapper.writeValueAsBytes(body)) + "\"";
    if (request.checkNotModified(etag)) {
      return ResponseEntity.status(HttpStatus.NOT_MODIFIED)
          .cacheControl(PUBLIC_READ)
          .eTag(etag)
          .build();
    }
    return ResponseEntity.ok().cacheControl(PUBLIC_READ).eTag(etag).body(body);
  }

  private static String sha256(byte[] content) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256은 모든 Java 플랫폼에 있어야 합니다", ex);
    }
  }
}
