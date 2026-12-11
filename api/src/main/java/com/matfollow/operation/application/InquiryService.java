package com.matfollow.operation.application;

import com.matfollow.operation.mail.MailQueue;
import com.matfollow.operation.persistence.InquiryMapper;
import com.matfollow.operation.persistence.PublicDocumentMapper;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ApiExceptionHandler.FieldProblem;
import com.matfollow.shared.error.ProblemCode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 로그인 없는 제보·문의 접수(설계 문서 F-11)와 개인정보 요청 본인 확인(F-12). 접수와 메일 요청은 한 트랜잭션이라 메일 요청을 넣지 못하면 접수도 되돌린다. IP별
 * 요청 제한과 출처 확인은 보안 필터가 먼저 한다.
 */
@Service
public class InquiryService {

  private static final Logger log = LoggerFactory.getLogger(InquiryService.class);

  static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
  static final String PRIVACY_REQUEST = "privacy_request";
  static final String INQUIRY_TYPE_GROUP = "inquiry_type";
  private static final String LANG = "ko";

  /** 가게와 함께 받아야 하는 유형(F-11 예외). */
  static final Set<String> PLACE_TYPES = Set.of("info_error", "link_error", "exclusion_request");

  /** 접수하자마자 운영자에게 알리는 유형(F-11 8단계). */
  static final Set<String> ALERT_TYPES = Set.of("rights_holder", "exclusion_request");

  /** 처리 전 회신 이메일 보관 날짜(F-11 "회신 이메일 파기"). 처리 완료 때 다시 계산한다. */
  static final int OPEN_RETENTION_DAYS = 90;

  /** 유형별 처리 기한(영업일, POL-INQ-03). 개인정보 요청은 달력 10일이라 따로 센다. */
  private static final Map<String, Integer> BUSINESS_DAYS =
      Map.of(
          "info_error", 3,
          "link_error", 1,
          "video_submission", 3,
          "exclusion_request", 5,
          "rights_holder", 1,
          "ad_inquiry", 3,
          "service_feedback", 3);

  static final Map<String, String> PRIVACY_KIND_LABELS =
      Map.of("access", "열람", "correction", "정정", "deletion", "삭제", "suspension", "처리정지");

  private final InquiryMapper inquiries;
  private final PublicDocumentMapper codes;
  private final Deadlines deadlines;
  private final MailQueue mails;
  private final PrivacyTokens tokens;
  private final InquiryProperties properties;
  private final Clock clock;

  public InquiryService(
      InquiryMapper inquiries,
      PublicDocumentMapper codes,
      Deadlines deadlines,
      MailQueue mails,
      PrivacyTokens tokens,
      InquiryProperties properties) {
    this.inquiries = inquiries;
    this.codes = codes;
    this.deadlines = deadlines;
    this.mails = mails;
    this.tokens = tokens;
    this.properties = properties;
    this.clock = Clock.systemUTC();
  }

  /**
   * 접수 요청. 길이·형식은 컨트롤러의 Bean Validation이 먼저 본다.
   *
   * @param website 허니팟 칸. 값이 있으면 봇
   * @param elapsedMs 화면을 연 뒤 보낼 때까지 걸린 시간
   */
  public record Submission(
      String typeCode,
      String requesterType,
      @Nullable String placeId,
      String body,
      @Nullable String linkUrl,
      @Nullable String replyEmail,
      boolean replyConsent,
      @Nullable String privacyKind,
      @Nullable String website,
      long elapsedMs) {}

  /** 접수 결과. 화면이 목표 처리 기한을 보인다(FR-INQ-04). */
  public record Receipt(LocalDate dueOn) {}

  @Transactional
  public Receipt submit(Submission submission) {
    LocalDate today = LocalDate.now(clock.withZone(SEOUL));
    if (looksLikeBot(submission)) {
      // 봇에게 실패를 알리지 않는다(F-11 4단계). 저장하지 않고 같은 모양으로 답한다.
      log.info("제보·문의 봇 거름: 허니팟 또는 짧은 작성 시간");
      return new Receipt(dueOn(submission.typeCode(), today));
    }
    Instant hourAgo = clock.instant().minus(Duration.ofHours(1));
    if (inquiries.countSince(hourAgo) >= properties.hourlyLimit()) {
      throw new ApiException(ProblemCode.RATE_LIMITED, "지금은 접수가 많습니다. 잠시 뒤 다시 보내 주세요.");
    }
    String typeLabel = typeLabel(submission.typeCode());
    if ("video_submission".equals(submission.typeCode()) && submission.linkUrl() == null) {
      throw invalid("linkUrl", "REQUIRED", "영상 주소를 적어 주세요.");
    }
    Long placeId = placeId(submission);
    String privacyKind = privacyKind(submission);
    String replyEmail = replyEmail(submission);

    LocalDate dueOn = dueOn(submission.typeCode(), today);
    boolean spam = inquiries.containsBlockedTerm("spam", submission.body());
    long id =
        inquiries.insert(
            placeId,
            submission.requesterType(),
            submission.typeCode(),
            submission.body(),
            submission.linkUrl(),
            replyEmail,
            replyEmail == null ? null : today.plusDays(OPEN_RETENTION_DAYS),
            privacyKind,
            spam ? "rejected" : "new",
            dueOn,
            spam ? "스팸 단어" : null);
    if (spam) {
      // 운영자가 목록에서 확인할 수 있게 남기고 메일은 보내지 않는다(F-11 6단계).
      return new Receipt(dueOn);
    }
    if (replyEmail != null) {
      if (privacyKind != null) {
        mails.enqueue(
            "privacy_verify",
            replyEmail,
            Map.of(
                "kindLabel", PRIVACY_KIND_LABELS.get(privacyKind),
                "verifyUrl", properties.webBaseUrl() + "/contact/verify?token=" + tokens.issue(id),
                "dueOn", dueOn.toString()));
      } else {
        mails.enqueue(
            "inquiry_received",
            replyEmail,
            Map.of(
                "typeLabel", typeLabel,
                "receivedOn", today.toString(),
                "dueOn", dueOn.toString()));
      }
    }
    if (ALERT_TYPES.contains(submission.typeCode())) {
      Map<String, Object> alert = new LinkedHashMap<>();
      alert.put("typeLabel", typeLabel);
      alert.put("inquiryId", id);
      alert.put("dueOn", dueOn.toString());
      mails.alertOperators("operator_alert", alert);
    }
    return new Receipt(dueOn);
  }

  /** 메일의 확인 링크로 본인을 확인한다. 토큰이 틀렸거나 만료되면 400 {@code VERIFICATION_TOKEN_INVALID}. */
  @Transactional
  public void verifyPrivacy(String token) {
    OptionalLong id = tokens.verify(token);
    if (id.isEmpty() || inquiries.markVerified(id.getAsLong()) == 0) {
      throw new ApiException(
          ProblemCode.VERIFICATION_TOKEN_INVALID, "확인 링크가 맞지 않거나 24시간이 지났습니다. 요청을 다시 보내 주세요.");
    }
  }

  /** 매일 정리: 보관 날짜가 지난 회신 이메일을 지운다(POL-PRIV-04). */
  @Scheduled(cron = "0 40 4 * * *", zone = "Asia/Seoul")
  @Transactional
  public void purgeReplyEmails() {
    int cleared = inquiries.purgeReplyEmails(LocalDate.now(clock.withZone(SEOUL)));
    if (cleared > 0) {
      log.info("보관 날짜가 지난 회신 이메일 {}건을 지웠습니다.", cleared);
    }
  }

  /** 유형별 처리 기한(F-24). 모르는 유형은 기본 3영업일(검증에서 걸러지므로 봇 응답에만 쓰인다). */
  LocalDate dueOn(String typeCode, LocalDate today) {
    if (PRIVACY_REQUEST.equals(typeCode)) {
      return deadlines.calendarDays(today, 10);
    }
    return deadlines.businessDays(today, BUSINESS_DAYS.getOrDefault(typeCode, 3));
  }

  private boolean looksLikeBot(Submission submission) {
    return (submission.website() != null && !submission.website().isEmpty())
        || submission.elapsedMs() < properties.minimumElapsed().toMillis();
  }

  private String typeLabel(String typeCode) {
    return codes.findActiveCodes(INQUIRY_TYPE_GROUP, LANG).stream()
        .filter(code -> code.code().equals(typeCode))
        .findFirst()
        .orElseThrow(() -> invalid("typeCode", "UNKNOWN_CODE", "문의 유형을 골라 주세요."))
        .label();
  }

  private @Nullable Long placeId(Submission submission) {
    String publicId = submission.placeId();
    if (publicId == null || publicId.isBlank()) {
      if (PLACE_TYPES.contains(submission.typeCode())) {
        throw invalid("placeId", "REQUIRED", "이 유형은 가게를 골라야 합니다.");
      }
      return null;
    }
    Long id = inquiries.findPlaceId(publicId);
    if (id == null) {
      throw invalid("placeId", "NOT_FOUND", "가게를 찾을 수 없습니다.");
    }
    return id;
  }

  private @Nullable String privacyKind(Submission submission) {
    boolean privacy = PRIVACY_REQUEST.equals(submission.typeCode());
    String kind = submission.privacyKind();
    if (privacy && (kind == null || !PRIVACY_KIND_LABELS.containsKey(kind))) {
      throw invalid("privacyKind", "REQUIRED", "요청 종류(열람·정정·삭제·처리정지)를 골라 주세요.");
    }
    return privacy ? kind : null;
  }

  private @Nullable String replyEmail(Submission submission) {
    String email = submission.replyEmail();
    if (email == null || email.isBlank()) {
      if (PRIVACY_REQUEST.equals(submission.typeCode())) {
        throw invalid("replyEmail", "REQUIRED", "본인 확인 메일을 받을 이메일을 적어 주세요.");
      }
      return null;
    }
    if (!submission.replyConsent()) {
      // 회신 이메일은 수집·이용 동의가 있어야 받는다(FR-INQ-02, 개인정보 보호법 제15조).
      throw invalid("replyConsent", "REQUIRED", "이메일 수집·이용에 동의해 주세요.");
    }
    return email.strip();
  }

  private static ApiException invalid(String field, String code, String detail) {
    return new ApiException(
        ProblemCode.VALIDATION_FAILED,
        detail,
        Map.of("errors", List.of(new FieldProblem(field, code))));
  }
}
