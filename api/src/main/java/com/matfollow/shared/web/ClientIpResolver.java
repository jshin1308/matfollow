package com.matfollow.shared.web;

import com.matfollow.shared.config.MatfollowProperties;
import com.matfollow.shared.config.MatfollowProperties.ClientIp.Source;
import jakarta.servlet.http.HttpServletRequest;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 요청한 사람의 IP를 정하는 단 하나의 함수. 요청 제한과 활동 기록({@code admin_audit_logs.client_ip})이 함께 쓴다.
 *
 * <p>배포에서는 CloudFront가 붙이는 {@code CloudFront-Viewer-Address}("IP:원본 포트")를 읽는다(결정 기록 0005). 서버는
 * CloudFront에서 오는 요청만 받지만, 앞단을 건너뛴 요청은 헤더를 꾸밀 수 있으므로 이 값은 IP별 제한 같은 보조 수단에만 쓴다. 값은 IP 글자 그대로만
 * 받고(DNS 조회 없음), 읽을 수 없으면 비어 있다.
 *
 * @see <a
 *     href="https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/adding-cloudfront-headers.html">CloudFront
 *     요청 헤더</a>
 */
@Component
public class ClientIpResolver {

  static final String CLOUDFRONT_VIEWER_ADDRESS_HEADER = "CloudFront-Viewer-Address";

  private static final int MAX_PORT = 65_535;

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
          case CLOUDFRONT -> withoutPort(request.getHeader(CLOUDFRONT_VIEWER_ADDRESS_HEADER));
        };
    return parseLiteral(value);
  }

  /**
   * 요청 제한에 쓰는 키. IPv4는 주소 그대로, IPv6는 앞 64비트(/64)로 묶는다. 가입자 한 명이 보통 /64 하나를 통째로 받으므로 주소만 바꿔 제한을 피하지
   * 못하게 한다(RFC 6177, OWASP "Blocking Brute Force Attacks").
   */
  public static String rateLimitKey(InetAddress address) {
    if (!(address instanceof Inet6Address)) {
      return address.getHostAddress();
    }
    byte[] bytes = address.getAddress();
    var prefix = new StringBuilder();
    for (int i = 0; i < 8; i += 2) {
      int hextet = ((bytes[i] & 0xff) << 8) | (bytes[i + 1] & 0xff);
      prefix.append(Integer.toHexString(hextet)).append(':');
    }
    return prefix.append(":/64").toString();
  }

  /**
   * "IP:포트"에서 IP만 떼어 낸다. IPv6는 콜론이 많으므로 마지막 콜론을 기준으로 나누고, 대괄호({@code [2001:db8::1]:443})도 받는다. 포트가
   * 없거나 숫자가 아니면 형식이 다른 값이라 null.
   */
  static @Nullable String withoutPort(@Nullable String value) {
    if (value == null) {
      return null;
    }
    String address = value.strip();
    int colon = address.lastIndexOf(':');
    if (colon < 0 || !isPort(address.substring(colon + 1))) {
      return null;
    }
    String host = address.substring(0, colon);
    if (host.startsWith("[") && host.endsWith("]")) {
      return host.substring(1, host.length() - 1);
    }
    return host;
  }

  private static boolean isPort(String value) {
    if (value.isEmpty() || value.length() > 5 || !value.chars().allMatch(Character::isDigit)) {
      return false;
    }
    return Integer.parseInt(value) <= MAX_PORT;
  }

  private static Optional<InetAddress> parseLiteral(@Nullable String value) {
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
