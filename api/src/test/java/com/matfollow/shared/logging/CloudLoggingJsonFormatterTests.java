package com.matfollow.shared.logging;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.pattern.ThrowableProxyConverter;
import ch.qos.logback.classic.spi.LoggingEvent;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.mock.env.MockEnvironment;

class CloudLoggingJsonFormatterTests {

  static final String TRACE_ID = "0af7651916cd43dd8448eb211c80319c";
  static final String SPAN_ID = "b7ad6b7169203331";

  final LoggerContext loggerContext = new LoggerContext();
  final Logger logger = loggerContext.getLogger("com.matfollow.Sample");
  ThrowableProxyConverter throwableProxyConverter;

  @BeforeEach
  void setUp() {
    throwableProxyConverter = new ThrowableProxyConverter();
    throwableProxyConverter.setContext(loggerContext);
    throwableProxyConverter.start();
  }

  CloudLoggingJsonFormatter formatter(String projectId) {
    var environment = new MockEnvironment();
    if (projectId != null) {
      environment.setProperty("matfollow.observability.gcp-project-id", projectId);
    }
    return new CloudLoggingJsonFormatter(environment, throwableProxyConverter);
  }

  LoggingEvent event(Level level, String message, Throwable error, Map<String, String> mdc) {
    var event = new LoggingEvent("test", logger, level, message, error, null);
    event.setInstant(Instant.parse("2026-12-10T05:06:07.123Z"));
    event.setThreadName("worker-1");
    event.setMDCPropertyMap(mdc);
    return event;
  }

  Map<String, Object> parse(String line) {
    return JsonParserFactory.getJsonParser().parseMap(line);
  }

  @Test
  void writesOneJsonLinePerEventWithCloudLoggingFields() {
    String line =
        formatter("matfollow-prod").format(event(Level.INFO, "첫 줄\n둘째 줄", null, Map.of()));

    assertThat(line).endsWith("\n");
    assertThat(line.strip()).doesNotContain("\n");
    assertThat(parse(line))
        .containsEntry("severity", "INFO")
        .containsEntry("message", "첫 줄\n둘째 줄")
        .containsEntry("time", "2026-12-10T05:06:07.123Z")
        .containsEntry("logger", "com.matfollow.Sample")
        .containsEntry("thread", "worker-1")
        .doesNotContainKeys("stack_trace", "logging.googleapis.com/trace");
  }

  @ParameterizedTest
  @CsvSource({"TRACE,DEBUG", "DEBUG,DEBUG", "INFO,INFO", "WARN,WARNING", "ERROR,ERROR"})
  void mapsLogbackLevelsToCloudLoggingSeverity(String level, String severity) {
    String line = formatter(null).format(event(Level.toLevel(level), "x", null, Map.of()));

    assertThat(parse(line)).containsEntry("severity", severity);
  }

  @Test
  void linksTheLogToTheTraceWhenProjectAndTraceAreKnown() {
    String line =
        formatter("matfollow-prod")
            .format(event(Level.INFO, "x", null, Map.of("traceId", TRACE_ID, "spanId", SPAN_ID)));

    assertThat(parse(line))
        .containsEntry("logging.googleapis.com/trace", "projects/matfollow-prod/traces/" + TRACE_ID)
        .containsEntry("logging.googleapis.com/spanId", SPAN_ID);
  }

  @Test
  void leavesTraceOutWhenProjectIsUnknown() {
    String line =
        formatter(" ")
            .format(event(Level.INFO, "x", null, Map.of("traceId", TRACE_ID, "spanId", SPAN_ID)));

    assertThat(parse(line))
        .doesNotContainKeys("logging.googleapis.com/trace", "logging.googleapis.com/spanId");
  }

  @Test
  void ignoresTraceIdsThatAreNotW3cHex() {
    String line =
        formatter("matfollow-prod")
            .format(
                event(Level.INFO, "x", null, Map.of("traceId", "../../x\"", "spanId", SPAN_ID)));

    assertThat(parse(line))
        .doesNotContainKeys("logging.googleapis.com/trace", "logging.googleapis.com/spanId");
  }

  @Test
  void addsStackTraceForErrorReporting() {
    String line =
        formatter(null)
            .format(event(Level.ERROR, "실패", new IllegalStateException("boom"), Map.of()));

    assertThat((String) parse(line).get("stack_trace"))
        .startsWith("java.lang.IllegalStateException: boom")
        .contains("\tat ");
  }
}
