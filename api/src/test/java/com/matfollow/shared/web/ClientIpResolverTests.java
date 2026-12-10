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

    assertThat(resolve(Source.REMOTE_ADDRESS, request)).isEqualTo("203.0.113.7");
  }

  @Test
  void firebaseHostingSourceUsesTheFahHeader() {
    var request = request("127.0.0.1");
    request.addHeader("X-Fah-Client-Ip", "203.0.113.9");
    request.addHeader("X-Forwarded-For", "198.51.100.1, 35.1.2.3");

    assertThat(resolve(Source.FIREBASE_HOSTING, request)).isEqualTo("203.0.113.9");
  }

  @Test
  void firebaseHostingSourceAcceptsIpv6() {
    var request = request("127.0.0.1");
    request.addHeader("X-Fah-Client-Ip", "2001:db8::1");

    assertThat(resolve(Source.FIREBASE_HOSTING, request)).isEqualTo("2001:db8:0:0:0:0:0:1");
  }

  @Test
  void firebaseHostingSourceWithoutHeaderIsUnknown() {
    assertThat(resolve(Source.FIREBASE_HOSTING, request("127.0.0.1"))).isNull();
  }

  @Test
  void loadBalancerSourceTakesTheSecondToLastForwardedValue() {
    var request = request("127.0.0.1");
    // 사용자가 꾸민 앞쪽 값(1.1.1.1)은 믿지 않는다. 부하 분산기가 "클라이언트 IP, 부하 분산기 IP"를 끝에 붙인다.
    request.addHeader("X-Forwarded-For", "1.1.1.1, 203.0.113.5, 34.120.0.1");

    assertThat(resolve(Source.LOAD_BALANCER, request)).isEqualTo("203.0.113.5");
  }

  @Test
  void loadBalancerSourceReadsRepeatedHeaders() {
    var request = request("127.0.0.1");
    request.addHeader("X-Forwarded-For", "1.1.1.1");
    request.addHeader("X-Forwarded-For", "203.0.113.5, 34.120.0.1");

    assertThat(resolve(Source.LOAD_BALANCER, request)).isEqualTo("203.0.113.5");
  }

  @Test
  void loadBalancerSourceWithSingleValueIsUnknown() {
    var request = request("127.0.0.1");
    request.addHeader("X-Forwarded-For", "203.0.113.5");

    assertThat(resolve(Source.LOAD_BALANCER, request)).isNull();
  }

  @Test
  void hostNamesAndGarbageAreNeverResolved() {
    for (String value : new String[] {"example.com", "localhost", "999.1.1.1", "", "1.2.3.4 x"}) {
      var request = request("127.0.0.1");
      request.addHeader("X-Fah-Client-Ip", value);

      assertThat(resolve(Source.FIREBASE_HOSTING, request)).as(value).isNull();
    }
  }
}
