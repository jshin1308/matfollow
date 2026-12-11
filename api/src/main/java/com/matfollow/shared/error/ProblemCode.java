package com.matfollow.shared.error;

import java.net.URI;
import java.util.Locale;
import org.springframework.http.HttpStatus;

/**
 * 오류 응답의 {@code code}. 화면과 시험이 기대는 안정된 값이라 이름을 바꾸지 않는다(API 명세서 6.2·6.3).
 *
 * <p>{@code title}은 개발·로그용 설명이고, 화면 문구는 화면이 {@code code}로 고른다.
 */
public enum ProblemCode {
  VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "입력 값이 올바르지 않습니다"),
  MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "요청 형식이 올바르지 않습니다"),
  UNSUPPORTED_API_VERSION(HttpStatus.BAD_REQUEST, "지원하지 않는 API 버전입니다"),
  INVALID_PAGE_TOKEN(HttpStatus.BAD_REQUEST, "목록 토큰이 올바르지 않습니다"),
  AUTHENTICATION_REQUIRED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다"),
  MFA_REQUIRED(HttpStatus.FORBIDDEN, "2단계 인증이 필요합니다"),
  PERMISSION_DENIED(HttpStatus.FORBIDDEN, "권한이 없습니다"),
  CSRF_INVALID(HttpStatus.FORBIDDEN, "요청 출처를 확인할 수 없습니다"),
  NOT_FOUND(HttpStatus.NOT_FOUND, "찾을 수 없습니다"),
  METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 메서드입니다"),
  NOT_ACCEPTABLE(HttpStatus.NOT_ACCEPTABLE, "줄 수 있는 응답 형식이 없습니다"),
  ALREADY_EXISTS(HttpStatus.CONFLICT, "이미 있습니다"),
  STATE_CONFLICT(HttpStatus.CONFLICT, "지금 상태에서는 할 수 없습니다"),
  PRECONDITION_FAILED(HttpStatus.PRECONDITION_FAILED, "다른 사람이 먼저 고쳤습니다"),
  PAYLOAD_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "요청 본문이 너무 큽니다"),
  UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "지원하지 않는 본문 형식입니다"),
  BUSINESS_RULE_VIOLATION(HttpStatus.UNPROCESSABLE_CONTENT, "업무 규칙에 맞지 않습니다"),
  PRECONDITION_REQUIRED(HttpStatus.PRECONDITION_REQUIRED, "If-Match 헤더가 필요합니다"),
  RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "요청이 너무 많습니다"),
  INTERNAL(HttpStatus.INTERNAL_SERVER_ERROR, "서버 오류입니다"),
  MAINTENANCE(HttpStatus.SERVICE_UNAVAILABLE, "점검 중입니다"),
  UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "잠시 쓸 수 없습니다"),

  // 업무 오류(API 명세서 6.3). 해당 기능을 만들 때 더한다.
  UNSUPPORTED_URL(HttpStatus.BAD_REQUEST, "해석할 수 없는 콘텐츠 주소입니다"),
  MEDIA_ALREADY_EXISTS(HttpStatus.CONFLICT, "이미 등록된 콘텐츠입니다"),
  INTAKE_ALREADY_CLAIMED(HttpStatus.CONFLICT, "다른 운영자가 입력 중입니다"),
  VISIT_ALREADY_LINKED(HttpStatus.CONFLICT, "이미 연결한 가게입니다"),
  PUBLISH_CHECKLIST_INCOMPLETE(HttpStatus.UNPROCESSABLE_CONTENT, "공개 체크리스트를 모두 확인하지 않았습니다"),
  PLACE_NOT_PUBLISHABLE(HttpStatus.UNPROCESSABLE_CONTENT, "근거를 공개할 수 없는 가게입니다"),
  LICENSE_ALREADY_LINKED(HttpStatus.CONFLICT, "이미 다른 가게에 연결된 인허가입니다"),
  PASSKEY_INVALID(HttpStatus.BAD_REQUEST, "패스키 등록 응답을 확인하지 못했습니다"),
  PASSKEY_REJECTED(HttpStatus.UNAUTHORIZED, "패스키 인증에 실패했습니다"),
  LAST_PASSKEY_REQUIRED(HttpStatus.UNPROCESSABLE_CONTENT, "마지막 패스키는 해제할 수 없습니다"),
  LAST_OWNER_REQUIRED(HttpStatus.UNPROCESSABLE_CONTENT, "마지막 소유자는 해제하거나 역할을 바꿀 수 없습니다"),
  INVITATION_INVALID(HttpStatus.BAD_REQUEST, "쓸 수 없는 초대입니다"),
  UNKNOWN_PERMISSION(HttpStatus.BAD_REQUEST, "없는 권한 이름입니다"),
  VERIFICATION_TOKEN_INVALID(HttpStatus.BAD_REQUEST, "확인 링크가 틀렸거나 만료되었습니다"),
  PRIVACY_NOT_VERIFIED(HttpStatus.UNPROCESSABLE_CONTENT, "본인 확인 전 개인정보 요청입니다"),
  RESTRICTION_PERIOD_INVALID(HttpStatus.UNPROCESSABLE_CONTENT, "노출 조치 기간이 규칙에 맞지 않습니다"),
  SYSTEM_ROLE_IMMUTABLE(HttpStatus.UNPROCESSABLE_CONTENT, "기본 역할은 지우거나 권한을 바꿀 수 없습니다");

  private static final String TYPE_BASE = "https://www.matfollow.com/problems/";

  private final HttpStatus status;
  private final String title;

  ProblemCode(HttpStatus status, String title) {
    this.status = status;
    this.title = title;
  }

  public HttpStatus status() {
    return status;
  }

  public String title() {
    return title;
  }

  /** 문제 종류 URI. 문서 페이지가 없어도 식별자로 쓴다(RFC 9457 3.1.1). */
  public URI type() {
    return URI.create(TYPE_BASE + name().toLowerCase(Locale.ROOT).replace('_', '-'));
  }

  /** 상태 코드만 아는 오류(프레임워크 예외)에 줄 공통 코드. */
  static ProblemCode forStatus(int status) {
    return switch (status) {
      case 400 -> MALFORMED_REQUEST;
      case 401 -> AUTHENTICATION_REQUIRED;
      case 403 -> PERMISSION_DENIED;
      case 404 -> NOT_FOUND;
      case 405 -> METHOD_NOT_ALLOWED;
      case 406 -> NOT_ACCEPTABLE;
      case 409 -> STATE_CONFLICT;
      case 412 -> PRECONDITION_FAILED;
      case 413 -> PAYLOAD_TOO_LARGE;
      case 415 -> UNSUPPORTED_MEDIA_TYPE;
      case 422 -> BUSINESS_RULE_VIOLATION;
      case 428 -> PRECONDITION_REQUIRED;
      case 429 -> RATE_LIMITED;
      case 503 -> UNAVAILABLE;
      default -> (status >= 500) ? INTERNAL : MALFORMED_REQUEST;
    };
  }
}
