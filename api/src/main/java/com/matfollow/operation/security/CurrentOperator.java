package com.matfollow.operation.security;

import com.matfollow.operation.application.OperatorProfile;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.FactorGrantedAuthority;

/** 운영 API 컨트롤러가 이 요청의 운영자와 인증 요소를 읽는 곳. */
public final class CurrentOperator {

  /** 패스키 인증 요소 이름. */
  public static final String PASSKEY = "passkey";

  /** 화면에 보이는 인증 요소 이름. */
  private static final Map<String, String> FACTOR_NAMES =
      Map.of(
          FactorGrantedAuthority.AUTHORIZATION_CODE_AUTHORITY,
          "oauth2",
          FactorGrantedAuthority.WEBAUTHN_AUTHORITY,
          PASSKEY);

  private CurrentOperator() {}

  /** {@link ActiveOperatorFilter}가 이 요청에서 확인한 운영자. 없으면 401. */
  public static OperatorProfile require(HttpServletRequest request) {
    if (request.getAttribute(ActiveOperatorFilter.CURRENT_OPERATOR) instanceof OperatorProfile p) {
      return p;
    }
    throw new ApiException(ProblemCode.AUTHENTICATION_REQUIRED, "로그인이 필요합니다.");
  }

  /** 이 세션이 거친 인증 요소({@code oauth2}, {@code passkey}). */
  public static List<String> factors(Authentication authentication) {
    return authentication.getAuthorities().stream()
        .filter(FactorGrantedAuthority.class::isInstance)
        .map(authority -> FACTOR_NAMES.get(authority.getAuthority()))
        .filter(java.util.Objects::nonNull)
        .distinct()
        .sorted()
        .toList();
  }

  /** 접속기록에 남길 클라이언트 IP. 읽지 못하면 앞단 설정 오류라 요청을 멈춘다(500). */
  public static java.net.InetAddress clientIp(
      HttpServletRequest request, com.matfollow.shared.web.ClientIpResolver clientIps) {
    return clientIps
        .resolve(request)
        .orElseThrow(() -> new IllegalStateException("클라이언트 IP를 알 수 없습니다(설정 확인 필요)"));
  }
}
