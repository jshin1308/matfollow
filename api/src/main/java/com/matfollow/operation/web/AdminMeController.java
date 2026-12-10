package com.matfollow.operation.web;

import com.matfollow.operation.security.CurrentOperator;
import com.matfollow.shared.web.ApiVersions;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 내 운영자 정보(API 명세서 9.1). 패스키 요소가 없어도 부를 수 있어야 화면이 "패스키를 등록하거나 인증하세요" 단계로 안내한다. */
@RestController
class AdminMeController {

  /** 내 운영자 정보. */
  record AdminMe(
      String publicId,
      String nickname,
      RoleSummary role,
      List<String> permissions,
      List<String> factors) {}

  /** 역할. */
  record RoleSummary(String code, String name) {}

  @GetMapping(path = "/admin/me", version = ApiVersions.V1)
  ResponseEntity<AdminMe> adminMe(HttpServletRequest request) {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    var operator = CurrentOperator.require(request);
    var body =
        new AdminMe(
            operator.publicId(),
            operator.nickname(),
            new RoleSummary(operator.roleCode(), operator.roleName()),
            operator.permissions(),
            CurrentOperator.factors(authentication));
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
  }
}
