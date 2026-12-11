package com.matfollow.shared.error;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.accept.InvalidApiVersionException;
import org.springframework.web.accept.MissingApiVersionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * 모든 API 오류를 RFC 9457 ProblemDetail로 바꾼다(API 명세서 6장).
 *
 * <p>Spring MVC 표준 예외 처리({@link ResponseEntityExceptionHandler})를 그대로 쓰고, 응답 직전에 우리 확장 필드({@code
 * code}, {@code traceId}, 입력 오류의 {@code errors})와 {@code Cache-Control: no-store}를 더한다. 예상하지 못한 예외는
 * 로그에만 남기고 응답에는 예외 이름·메시지·SQL을 넣지 않는다.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

  private final ObjectProvider<Tracer> tracer;

  public ApiExceptionHandler(ObjectProvider<Tracer> tracer) {
    this.tracer = tracer;
  }

  @ExceptionHandler(ApiException.class)
  ResponseEntity<Object> handleApiException(ApiException ex, WebRequest request) {
    var body = ProblemDetail.forStatusAndDetail(ex.code().status(), ex.getMessage());
    return handleExceptionInternal(ex, body, new HttpHeaders(), ex.code().status(), request);
  }

  /**
   * 보안 예외는 여기서 답하지 않고 Spring Security({@code ExceptionTranslationFilter})에 돌려준다. 그래야 로그인하지 않은 요청은
   * 401, 로그인한 요청은 403으로 갈리고, 응답 형식은 보안 설정이 이 처리기로 다시 넘겨 같아진다. 아래 {@code Exception} 처리기가 500으로 삼키지
   * 않게 한다(Spring Security 참조 문서 "Handling Security Exceptions").
   */
  @ExceptionHandler({AccessDeniedException.class, AuthenticationException.class})
  void rethrowSecurityException(RuntimeException ex) {
    throw ex;
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<Object> handleUnexpected(Exception ex, WebRequest request) {
    log.error("처리하지 못한 예외: {}", describe(request), ex);
    var status = ProblemCode.INTERNAL.status();
    var body = ProblemDetail.forStatusAndDetail(status, "요청을 처리하지 못했습니다. traceId로 로그를 찾을 수 있습니다.");
    return handleExceptionInternal(ex, body, new HttpHeaders(), status, request);
  }

  @Override
  protected @Nullable ResponseEntity<Object> handleExceptionInternal(
      Exception ex,
      @Nullable Object body,
      HttpHeaders headers,
      HttpStatusCode statusCode,
      WebRequest request) {
    var noStore = new HttpHeaders();
    noStore.putAll(headers);
    noStore.setCacheControl(CacheControl.noStore());
    var response = super.handleExceptionInternal(ex, body, noStore, statusCode, request);
    if (response != null && response.getBody() instanceof ProblemDetail problem) {
      enrich(problem, ex, request);
    }
    return response;
  }

  private void enrich(ProblemDetail problem, Exception ex, WebRequest request) {
    ProblemCode code = codeFor(ex, problem.getStatus());
    List<FieldProblem> errors = fieldProblems(ex);

    problem.setType(code.type());
    problem.setTitle(code.title());
    if (problem.getInstance() == null && request instanceof ServletWebRequest servlet) {
      problem.setInstance(java.net.URI.create(servlet.getRequest().getRequestURI()));
    }
    problem.setProperty("code", code.name());
    problem.setProperty("traceId", currentTraceId());
    if (ex instanceof ApiException api) {
      api.properties().forEach(problem::setProperty);
    }
    if (code == ProblemCode.VALIDATION_FAILED) {
      // 업무 규칙에서 던진 입력 오류(ApiException)는 그 설명을 그대로 둔다. 필드 검증 오류만 건수로 요약한다.
      // 업무 규칙이 errors를 직접 준 경우(어느 칸인지 알 때)는 그 목록을 둔다.
      if (!(ex instanceof ApiException)) {
        problem.setDetail("입력 값 %d개가 올바르지 않습니다.".formatted(errors.size()));
      }
      if (!(ex instanceof ApiException api && api.properties().containsKey("errors"))) {
        problem.setProperty("errors", errors);
      }
    }
  }

  private static ProblemCode codeFor(Exception ex, int status) {
    return switch (ex) {
      case ApiException api -> api.code();
      case MethodArgumentNotValidException ignored -> ProblemCode.VALIDATION_FAILED;
      case HandlerMethodValidationException ignored -> ProblemCode.VALIDATION_FAILED;
      case MissingServletRequestParameterException ignored -> ProblemCode.VALIDATION_FAILED;
      case InvalidApiVersionException ignored -> ProblemCode.UNSUPPORTED_API_VERSION;
      case MissingApiVersionException ignored -> ProblemCode.UNSUPPORTED_API_VERSION;
      case HttpMediaTypeNotAcceptableException ignored -> ProblemCode.NOT_ACCEPTABLE;
      default -> ProblemCode.forStatus(status);
    };
  }

  /** 입력 오류 목록. {@code field}는 요청 JSON 경로({@code items[0].name}), {@code code}는 검증 종류. */
  private static List<FieldProblem> fieldProblems(Exception ex) {
    List<FieldProblem> errors = new ArrayList<>();
    switch (ex) {
      case MethodArgumentNotValidException invalid -> addAll(errors, invalid.getBindingResult());
      case HandlerMethodValidationException invalid ->
          invalid
              .getParameterValidationResults()
              .forEach(result -> {
                if (result instanceof ParameterErrors parameterErrors) {
                  addAll(errors, parameterErrors);
                } else {
                  String name = result.getMethodParameter().getParameterName();
                  result
                      .getResolvableErrors()
                      .forEach(e -> errors.add(new FieldProblem(name, constraintCode(e))));
                }
              });
      case MissingServletRequestParameterException missing ->
          errors.add(new FieldProblem(missing.getParameterName(), "REQUIRED"));
      default -> {}
    }
    return errors;
  }

  private static void addAll(
      List<FieldProblem> errors, org.springframework.validation.Errors source) {
    for (FieldError fieldError : source.getFieldErrors()) {
      errors.add(new FieldProblem(fieldError.getField(), constraintCode(fieldError)));
    }
    if (source instanceof BindingResult bindingResult) {
      bindingResult
          .getGlobalErrors()
          .forEach(e -> errors.add(new FieldProblem(e.getObjectName(), constraintCode(e))));
    }
  }

  private static final Map<String, String> CONSTRAINT_CODES =
      Map.ofEntries(
          Map.entry("NotNull", "REQUIRED"),
          Map.entry("NotBlank", "REQUIRED"),
          Map.entry("NotEmpty", "REQUIRED"),
          Map.entry("Size", "SIZE"),
          Map.entry("Length", "SIZE"),
          Map.entry("Pattern", "PATTERN"),
          Map.entry("Email", "EMAIL"),
          Map.entry("Min", "RANGE"),
          Map.entry("Max", "RANGE"),
          Map.entry("DecimalMin", "RANGE"),
          Map.entry("DecimalMax", "RANGE"),
          Map.entry("Positive", "RANGE"),
          Map.entry("PositiveOrZero", "RANGE"),
          Map.entry("Negative", "RANGE"),
          Map.entry("NegativeOrZero", "RANGE"),
          Map.entry("Range", "RANGE"),
          Map.entry("Digits", "RANGE"),
          Map.entry("typeMismatch", "TYPE"));

  /** 제약 애너테이션 이름(MessageSourceResolvable의 가장 짧은 코드)을 안정된 대문자 코드로 바꾼다. */
  private static String constraintCode(MessageSourceResolvable error) {
    String[] codes = error.getCodes();
    if (codes == null || codes.length == 0) {
      return "INVALID";
    }
    String constraint = codes[codes.length - 1];
    String mapped = CONSTRAINT_CODES.get(constraint);
    if (mapped != null) {
      return mapped;
    }
    return constraint.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toUpperCase(Locale.ROOT);
  }

  private @Nullable String currentTraceId() {
    Tracer current = tracer.getIfAvailable();
    Span span = (current != null) ? current.currentSpan() : null;
    if (span == null) {
      return null;
    }
    String traceId = span.context().traceId();
    return traceId.isEmpty() || traceId.chars().allMatch(c -> c == '0') ? null : traceId;
  }

  private static String describe(WebRequest request) {
    return (request instanceof ServletWebRequest servlet)
        ? servlet.getHttpMethod() + " " + servlet.getRequest().getRequestURI()
        : request.getDescription(false);
  }

  /** 입력 오류 한 건. */
  public record FieldProblem(String field, String code) {}
}
