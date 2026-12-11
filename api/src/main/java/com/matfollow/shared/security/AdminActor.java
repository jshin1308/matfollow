package com.matfollow.shared.security;

import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.util.UUID;

/**
 * 운영 API를 부른 운영자와 접속 IP. 운영 모듈의 로그인 필터가 요청마다 DB에서 확인한 뒤 요청 속성에 넣고, 다른 모듈(가게·콘텐츠)은 이 형식만 쓴다(결정 기록
 * 0011·0028). 활동 기록({@code admin_audit_logs})과 {@code created_by}·{@code updated_by}에 쓴다.
 *
 * @param userId 회원 번호
 * @param publicId 공개 번호
 * @param clientIp 접속 IP(활동 기록)
 */
public record AdminActor(UUID userId, String publicId, InetAddress clientIp) {

  /** 요청 속성 이름. */
  public static final String ATTRIBUTE = AdminActor.class.getName();

  /** 이 요청의 운영자. 로그인 필터를 거치지 않은 요청이면 401. */
  public static AdminActor require(HttpServletRequest request) {
    if (request.getAttribute(ATTRIBUTE) instanceof AdminActor actor) {
      return actor;
    }
    throw new ApiException(ProblemCode.AUTHENTICATION_REQUIRED, "로그인이 필요합니다.");
  }
}
