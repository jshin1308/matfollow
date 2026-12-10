package com.matfollow.shared.web;

import com.matfollow.shared.config.MatfollowProperties;
import com.matfollow.shared.config.MatfollowProperties.ClientIp.Source;
import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 요청한 사람의 IP를 정하는 단 하나의 함수. 요청 제한과 활동 기록({@code admin_audit_logs.client_ip})이 함께 쓴다.
 *
 * <p>앞단(Firebase Hosting·부하 분산기)을 건너뛴 요청은 헤더를 꾸밀 수 있으므로 이 값은 IP별 제한 같은 보조 수단에만 쓴다. 값은 IP 글자 그대로만
 * 받고(DNS 조회 없음), 읽을 수 없으면 비어 있다.
 */
@Component
public class ClientIpResolver {

  static final String FIREBASE_HOSTING_HEADER = "X-Fah-Client-Ip";
  static final String FORWARDED_FOR_HEADER = "X-Forwarded-For";

  private final Source source;

  @Autowired
  public ClientIpResolver(MatfollowProperties properties) {
    this(properties.clientIp().source());
  }

  ClientIpResolver(Source source) {
    this.source = source;
  }

  public Optional<InetAddress> resolve(HttpServletRequest request) {
    String value =
        switch (source) {
          case REMOTE_ADDRESS -> request.getRemoteAddr();
          case FIREBASE_HOSTING -> request.getHeader(FIREBASE_HOSTING_HEADER);
          case LOAD_BALANCER -> secondToLastForwardedFor(request);
        };
    return parseLiteral(value);
  }

  /** 부하 분산기는 받은 값 끝에 "클라이언트 IP, 부하 분산기 IP"를 붙인다. 사용자가 보낸 앞쪽 값은 믿지 않는다. */
  private static String secondToLastForwardedFor(HttpServletRequest request) {
    List<String> values = new ArrayList<>();
    for (String header : Collections.list(request.getHeaders(FORWARDED_FOR_HEADER))) {
      for (String part : header.split(",")) {
        values.add(part.strip());
      }
    }
    return (values.size() >= 2) ? values.get(values.size() - 2) : null;
  }

  private static Optional<InetAddress> parseLiteral(String value) {
    if (value == null || value.isBlank()) {
      return Optional.empty();
    }
    try {
      return Optional.of(InetAddress.ofLiteral(value.strip()));
    } catch (IllegalArgumentException notAnIpLiteral) {
      return Optional.empty();
    }
  }
}
