package com.matfollow.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.TestcontainersConfiguration;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.boot.micrometer.tracing.test.autoconfigure.AutoConfigureTracing;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 실제 HTTP로 운영 기본기(추적 전파, 상태 확인 엔드포인트 노출 범위)를 확인한다. */
@SpringBootTest(
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = "management.endpoint.health.group.readiness.show-components=always")
@AutoConfigureTracing
@Import({TestcontainersConfiguration.class, OperationalEndpointsTests.TraceEchoConfig.class})
class OperationalEndpointsTests {

  static final String TRACE_ID = "0af7651916cd43dd8448eb211c80319c";
  static final String PARENT_SPAN_ID = "b7ad6b7169203331";

  @Value("${local.server.port}")
  int port;

  final HttpClient http = HttpClient.newHttpClient();

  /** 요청을 처리하는 스레드의 MDC(로그에 찍히는 값)를 그대로 돌려주는 시험 전용 엔드포인트. */
  @RestController
  static class TraceEchoController {
    @GetMapping("/test/trace")
    Map<String, String> trace() {
      return Map.of(
          "traceId", String.valueOf(MDC.get("traceId")),
          "spanId", String.valueOf(MDC.get("spanId")));
    }
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class TraceEchoConfig {
    @Bean
    TraceEchoController traceEchoController() {
      return new TraceEchoController();
    }
  }

  HttpResponse<String> get(String path, String... headers)
      throws IOException, InterruptedException {
    var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
    if (headers.length > 0) {
      request.headers(headers);
    }
    return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
  }

  Map<String, Object> json(HttpResponse<String> response) {
    return JsonParserFactory.getJsonParser().parseMap(response.body());
  }

  @Test
  void continuesTheCallersW3cTrace() throws Exception {
    var response =
        get("/api/v1/test/trace", "traceparent", "00-" + TRACE_ID + "-" + PARENT_SPAN_ID + "-01");

    assertThat(response.statusCode()).isEqualTo(200);
    var body = json(response);
    assertThat(body).containsEntry("traceId", TRACE_ID);
    assertThat((String) body.get("spanId")).matches("[0-9a-f]{16}").isNotEqualTo(PARENT_SPAN_ID);
  }

  @Test
  void startsANewTraceWithoutTraceparent() throws Exception {
    var body = json(get("/api/v1/test/trace"));

    assertThat((String) body.get("traceId")).matches("[0-9a-f]{32}").isNotEqualTo(TRACE_ID);
  }

  @Test
  void livenessIsUp() throws Exception {
    var response = get("/actuator/health/liveness");

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(json(response)).containsEntry("status", "UP");
  }

  @Test
  void readinessIncludesTheDatabase() throws Exception {
    var response = get("/actuator/health/readiness");

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(json(response)).containsEntry("status", "UP");
    assertThat(response.body()).contains("\"db\"").contains("\"readinessState\"");
  }

  @Test
  void healthHidesDetails() throws Exception {
    var response = get("/actuator/health");

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(json(response)).containsOnlyKeys("status", "groups");
  }

  @Test
  void otherActuatorEndpointsAreNotExposed() throws Exception {
    // 노출하지 않은 끝점은 보안 설정의 기본 거부가 먼저 막는다(401). 노출 목록 자체는 management.endpoints.web.exposure.include.
    for (String path : new String[] {"/actuator/env", "/actuator/beans", "/actuator/info"}) {
      assertThat(get(path).statusCode()).as(path).isEqualTo(401);
    }
  }
}
