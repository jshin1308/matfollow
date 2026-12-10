package com.matfollow.shared.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.pattern.ThrowableProxyConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.boot.json.JsonWriter;
import org.springframework.boot.logging.structured.JsonWriterStructuredLogFormatter;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

/**
 * Cloud Logging이 읽는 JSON 한 줄 형식(구조화 로그).
 *
 * <p>Cloud Run이 표준 출력의 JSON을 읽어 {@code severity}·{@code time}을 로그 항목에 쓰고, {@code
 * logging.googleapis.com/trace}로 같은 요청의 로그를 Cloud Trace와 묶는다. 예외는 Error Reporting이 읽도록 {@code
 * stack_trace}에 둔다. 설정: {@code logging.structured.format.console}에 이 클래스 이름.
 *
 * @see <a href="https://cloud.google.com/logging/docs/structured-logging">Cloud Logging 구조화 로그</a>
 */
public class CloudLoggingJsonFormatter extends JsonWriterStructuredLogFormatter<ILoggingEvent> {

  static final String PROJECT_ID_PROPERTY = "matfollow.observability.gcp-project-id";

  private static final Pattern TRACE_ID = Pattern.compile("[0-9a-f]{32}");
  private static final Pattern SPAN_ID = Pattern.compile("[0-9a-f]{16}");

  /** Spring Boot가 로그 시스템을 준비할 때 생성자 인자를 넣어 만든다. */
  public CloudLoggingJsonFormatter(
      Environment environment, ThrowableProxyConverter throwableProxyConverter) {
    super(members(environment.getProperty(PROJECT_ID_PROPERTY), throwableProxyConverter), null);
  }

  private static java.util.function.Consumer<JsonWriter.Members<ILoggingEvent>> members(
      String projectId, ThrowableProxyConverter throwableProxyConverter) {
    String project = StringUtils.hasText(projectId) ? projectId.strip() : null;
    return members -> {
      members.add("time", event -> event.getInstant().toString());
      members.add("severity", event -> severity(event.getLevel()));
      members.add("message", ILoggingEvent::getFormattedMessage);
      members.add("logger", ILoggingEvent::getLoggerName);
      members.add("thread", ILoggingEvent::getThreadName);
      members.add("logging.googleapis.com/trace", event -> traceName(project, event)).whenNotNull();
      members.add("logging.googleapis.com/spanId", event -> spanId(project, event)).whenNotNull();
      members
          .add("stack_trace", event -> event)
          .whenNotNull(ILoggingEvent::getThrowableProxy)
          .as(throwableProxyConverter::convert);
    };
  }

  static String severity(Level level) {
    return switch (level.toInt()) {
      case Level.ERROR_INT -> "ERROR";
      case Level.WARN_INT -> "WARNING";
      case Level.INFO_INT -> "INFO";
      default -> "DEBUG";
    };
  }

  private static String traceName(String project, ILoggingEvent event) {
    String traceId = validTraceId(project, event);
    return (traceId != null) ? "projects/" + project + "/traces/" + traceId : null;
  }

  private static String spanId(String project, ILoggingEvent event) {
    if (validTraceId(project, event) == null) {
      return null;
    }
    String spanId = mdc(event).get("spanId");
    return (spanId != null && SPAN_ID.matcher(spanId).matches()) ? spanId : null;
  }

  /** 프로젝트를 모르거나 MDC의 traceId가 W3C 형식(소문자 16진수 32자)이 아니면 null. */
  private static String validTraceId(String project, ILoggingEvent event) {
    if (project == null) {
      return null;
    }
    String traceId = mdc(event).get("traceId");
    return (traceId != null && TRACE_ID.matcher(traceId).matches()) ? traceId : null;
  }

  private static Map<String, String> mdc(ILoggingEvent event) {
    Map<String, String> mdc = event.getMDCPropertyMap();
    return (mdc != null) ? mdc : Map.of();
  }
}
