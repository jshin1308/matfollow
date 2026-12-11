package com.matfollow.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.matfollow.shared.config.MatfollowProperties.ClientIp.Source;
import java.net.InetAddress;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class ClientIpResolverTests {

  static MockHttpServletRequest request(String remoteAddr) {
    var request = new MockHttpServletRequest();
    request.setRemoteAddr(remoteAddr);
    return request;
  }

  static MockHttpServletRequest viaCloudFront(String viewerAddress) {
    var request = request("10.0.1.25");
    request.addHeader("CloudFront-Viewer-Address", viewerAddress);
    return request;
  }

  static String resolve(Source source, MockHttpServletRequest request) {
    return new ClientIpResolver(source)
        .resolve(request)
        .map(InetAddress::getHostAddress)
        .orElse(null);
  }

  @Test
  void remoteAddressSourceUsesTheSocketPeer() {
    var request = request("203.0.113.7");
    request.addHeader("X-Forwarded-For", "198.51.100.1");
    request.addHeader("CloudFront-Viewer-Address", "198.51.100.2:443");

    assertThat(resolve(Source.REMOTE_ADDRESS, request)).isEqualTo("203.0.113.7");
  }

  @Test
  void cloudFrontSourceDropsTheSourcePort() {
    var request = viaCloudFront("198.51.100.10:46532");
    // 사용자가 보낸 X-Forwarded-For는 믿지 않는다.
    request.addHeader("X-Forwarded-For", "1.1.1.1");

    assertThat(resolve(Source.CLOUDFRONT, request)).isEqualTo("198.51.100.10");
  }

  @Test
  void cloudFrontSourceAcceptsIpv6WithAndWithoutBrackets() {
    assertThat(resolve(Source.CLOUDFRONT, viaCloudFront("2001:db8::1:46532")))
        .isEqualTo("2001:db8:0:0:0:0:0:1");
    assertThat(resolve(Source.CLOUDFRONT, viaCloudFront("[2001:db8::1]:46532")))
        .isEqualTo("2001:db8:0:0:0:0:0:1");
  }

  @Test
  void cloudFrontSourceWithoutHeaderIsUnknown() {
    assertThat(resolve(Source.CLOUDFRONT, request("10.0.1.25"))).isNull();
  }

  @Test
  void cloudFrontValuesWithoutAValidPortAreNeverResolved() {
    for (String value :
        new String[] {
          "198.51.100.10", "198.51.100.10:", "198.51.100.10:http", "198.51.100.10:65536", "[::1]"
        }) {
      assertThat(resolve(Source.CLOUDFRONT, viaCloudFront(value))).as(value).isNull();
    }
  }

  @Test
  void hostNamesAndGarbageAreNeverResolved() {
    for (String value :
        new String[] {"example.com:443", "localhost:443", "999.1.1.1:443", "", "1.2.3.4 x:443"}) {
      assertThat(resolve(Source.CLOUDFRONT, viaCloudFront(value))).as(value).isNull();
    }
  }

  @Test
  void rateLimitKeyGroupsIpv6ByItsSlash64Prefix() throws Exception {
    // 한 가입자가 받는 IPv6 /64 안에서 주소를 바꿔 가며 제한을 피하지 못하게 한다.
    assertThat(ClientIpResolver.rateLimitKey(InetAddress.ofLiteral("2001:db8:1:2:aaaa::1")))
        .isEqualTo(ClientIpResolver.rateLimitKey(InetAddress.ofLiteral("2001:db8:1:2:bbbb::9")))
        .isEqualTo("2001:db8:1:2::/64");
    assertThat(ClientIpResolver.rateLimitKey(InetAddress.ofLiteral("2001:db8:1:3::1")))
        .isEqualTo("2001:db8:1:3::/64");
  }

  @Test
  void rateLimitKeyKeepsIpv4AsIs() {
    assertThat(ClientIpResolver.rateLimitKey(InetAddress.ofLiteral("203.0.113.7")))
        .isEqualTo("203.0.113.7");
  }
}
