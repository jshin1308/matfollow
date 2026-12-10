package com.matfollow.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.matfollow.ApiTest;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.http.client.HttpRedirects;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/** 외부 HTTP 호출은 모든 클라이언트에 같은 시간 제한이 걸린다(설계 문서: 연결 2초, 응답 5초). */
@ApiTest
class OutboundHttpClientSettingsTests {

  @Autowired HttpClientSettings settings;
  @Autowired RestClient.Builder restClientBuilder;

  @Test
  void appliesProjectTimeoutsAndDoesNotFollowRedirects() {
    assertThat(settings.connectTimeout()).isEqualTo(Duration.ofSeconds(2));
    assertThat(settings.readTimeout()).isEqualTo(Duration.ofSeconds(5));
    assertThat(settings.redirects()).isEqualTo(HttpRedirects.DONT_FOLLOW);
  }

  @Test
  void slowServerFailsAtTheReadTimeout() throws Exception {
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/slow",
        exchange -> {
          try {
            Thread.sleep(Duration.ofSeconds(8));
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
          }
          exchange.sendResponseHeaders(204, -1);
          exchange.close();
        });
    server.start();
    try {
      var client =
          restClientBuilder.baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).build();
      long started = System.nanoTime();

      assertThatExceptionOfType(ResourceAccessException.class)
          .isThrownBy(() -> client.get().uri("/slow").retrieve().toBodilessEntity());
      assertThat(Duration.ofNanos(System.nanoTime() - started))
          .isBetween(Duration.ofMillis(4500), Duration.ofMillis(7000));
    } finally {
      server.stop(0);
    }
  }
}
