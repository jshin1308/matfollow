package com.matfollow.operation.web;

import com.matfollow.operation.application.EventService;
import com.matfollow.operation.application.InquiryService;
import com.matfollow.operation.application.InquiryService.Submission;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.web.ApiVersions;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 로그인 없는 쓰기: 제보·문의 접수, 개인정보 요청 본인 확인, 행동 로그(API 명세서 8.4). 출처 확인과 IP별 요청 제한은 보안 필터가 먼저 한다. */
@RestController
class PublicInquiriesController {

  /** 행동 로그 본문 상한. 20건 묶음이 넉넉히 들어간다. */
  static final int MAX_EVENT_BODY = 16 * 1024;

  private final InquiryService inquiries;
  private final EventService events;
  private final JsonMapper json;

  PublicInquiriesController(InquiryService inquiries, EventService events, JsonMapper json) {
    this.inquiries = inquiries;
    this.events = events;
    this.json = json;
  }

  record InquiryRequest(
      @Schema(description = "공통 코드 inquiry_type") @NotBlank @Size(max = 30) String typeCode,
      @Schema(description = "visitor(일반)·owner(가게 관계자)") @NotNull @Pattern(regexp = "visitor|owner")
          String requesterType,
      @Schema(description = "가게 공개 번호. 정보 오류·근거 연결 오류·노출 제외 요청이면 필수") @Nullable @Size(max = 10)
          String placeId,
      @NotBlank @Size(max = 1000) String body,
      @Schema(description = "참고 링크(https)")
          @Nullable
          @Size(max = 500)
          @Pattern(regexp = "^https://[^\\s/@?#]+([/?#]\\S*)?$")
          String linkUrl,
      @Schema(description = "회신 이메일. 개인정보 요청이면 필수") @Nullable @Size(max = 254) @Email
          String replyEmail,
      @Schema(description = "회신 이메일 수집·이용 동의. 회신 이메일을 넣으면 true여야 한다")
          @Nullable Boolean replyConsent,
      @Schema(description = "개인정보 요청 종류: access·correction·deletion·suspension")
          @Nullable String privacyKind,
      @Schema(description = "허니팟. 화면은 비워 보낸다") @Nullable @Size(max = 200) String website,
      @Schema(description = "화면을 연 뒤 보낼 때까지 걸린 시간(밀리초)") @NotNull @PositiveOrZero Long elapsedMs) {}

  record InquiryAccepted(@Schema(description = "늘 received") String status, LocalDate dueOn) {}

  record VerificationRequest(@NotBlank @Size(max = 200) String token) {}

  record EventItem(
      @Schema(
              description =
                  "page_view·place_view·video_play·directions_click·booking_click·share_click·search·search_zero·find_lookup·save_place·web_vitals")
          String type,
      Instant occurredAt,
      @Nullable String placeId,
      @Schema(description = "search·video_link·map·share·direct") @Nullable String entry,
      @Schema(description = "종류별로 정한 키만 남는다") @Nullable Map<String, Object> props) {}

  record EventBatch(
      @Nullable String anonId,
      @Schema(description = "mobile·tablet·desktop") @Nullable String device,
      @Size(max = EventService.MAX_EVENTS) List<EventItem> events) {}

  /** 제보·문의 접수. 받으면 202와 목표 처리 기한. 봇으로 본 요청도 같은 답을 받는다(F-11 4단계). */
  @PostMapping(path = "/inquiries", version = ApiVersions.V1)
  ResponseEntity<InquiryAccepted> submit(@Valid @RequestBody InquiryRequest body) {
    var receipt =
        inquiries.submit(
            new Submission(
                body.typeCode(),
                body.requesterType(),
                body.placeId(),
                body.body(),
                body.linkUrl(),
                body.replyEmail(),
                Boolean.TRUE.equals(body.replyConsent()),
                body.privacyKind(),
                body.website(),
                body.elapsedMs()));
    return ResponseEntity.status(HttpStatus.ACCEPTED)
        .cacheControl(CacheControl.noStore())
        .body(new InquiryAccepted("received", receipt.dueOn()));
  }

  /** 개인정보 요청 본인 확인. 틀렸거나 만료된 토큰은 400 {@code VERIFICATION_TOKEN_INVALID}. */
  @PostMapping(path = "/privacy-verifications", version = ApiVersions.V1)
  ResponseEntity<Void> verify(@Valid @RequestBody VerificationRequest body) {
    inquiries.verifyPrivacy(body.token());
    return ResponseEntity.noContent().build();
  }

  /**
   * 행동 로그 묶음(최대 20건). 화면이 {@code navigator.sendBeacon}으로 보내므로 {@code text/plain}의 JSON도 받는다. 정해지지
   * 않은 종류·키는 버리고 204.
   */
  @PostMapping(
      path = "/events",
      version = ApiVersions.V1,
      consumes = {MediaType.APPLICATION_JSON_VALUE, MediaType.TEXT_PLAIN_VALUE})
  ResponseEntity<Void> events(
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              content = {
                @Content(
                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = EventBatch.class)),
                @Content(
                    mediaType = MediaType.TEXT_PLAIN_VALUE,
                    schema = @Schema(implementation = EventBatch.class))
              })
          @RequestBody
          String body) {
    if (body.length() > MAX_EVENT_BODY) {
      throw new ApiException(ProblemCode.PAYLOAD_TOO_LARGE, "행동 로그 묶음이 너무 큽니다.");
    }
    JsonNode batch;
    try {
      batch = json.readTree(body);
    } catch (JacksonException ex) {
      throw new ApiException(ProblemCode.MALFORMED_REQUEST, "JSON 형식이 아닙니다.");
    }
    events.record(batch);
    return ResponseEntity.noContent().build();
  }
}
