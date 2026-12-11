package com.matfollow.operation.web;

import com.matfollow.shared.web.ApiVersions;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 화면 오류 보고(FR-EVT-06, 아키텍처 설계서 "오류"). 서버 예외와 같은 로그(CloudWatch Logs)에 남겨 함께 본다. 이메일·긴 숫자·질의 문자열은 지우고
 * 남긴다(NFR-PRIV-02).
 */
@RestController
class ClientErrorsController {

  private static final Logger log = LoggerFactory.getLogger("client-error");
  private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+");
  private static final Pattern LONG_DIGITS = Pattern.compile("[0-9]{7,}");

  record ClientError(
      @Schema(description = "오류 메시지") @NotBlank @Size(max = 500) String message,
      @Schema(description = "화면 경로(질의 문자열 없이)") @Nullable @Size(max = 200) String path,
      @Schema(description = "오류 이름(TypeError 등)") @Nullable @Size(max = 60) String name,
      @Schema(description = "앱 판(커밋)") @Nullable @Size(max = 40) String release) {}

  @PostMapping(path = "/client-errors", version = ApiVersions.V1)
  ResponseEntity<Void> report(@Valid @RequestBody ClientError body) {
    log.warn(
        "화면 오류 {} {}: {} ({})",
        clean(body.name()),
        clean(body.path() == null ? null : body.path().split("[?#]", 2)[0]),
        clean(body.message()),
        clean(body.release()));
    return ResponseEntity.noContent().build();
  }

  static String clean(@Nullable String value) {
    if (value == null) {
      return "-";
    }
    String text = EMAIL.matcher(value).replaceAll("***");
    text = LONG_DIGITS.matcher(text).replaceAll("***");
    // 로그 줄 위조를 막으려고 줄바꿈을 없앤다.
    return text.replaceAll("[\\r\\n\\t]", " ");
  }
}
