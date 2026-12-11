package com.matfollow.operation.web;

import com.matfollow.operation.application.AdminService;
import com.matfollow.operation.application.AdminService.Actor;
import com.matfollow.operation.application.AdminService.AdminView;
import com.matfollow.operation.application.OperatorProfile;
import com.matfollow.operation.application.PasskeyResetService;
import com.matfollow.operation.security.CurrentOperator;
import com.matfollow.shared.security.Permission;
import com.matfollow.shared.security.RequiresPermission;
import com.matfollow.shared.web.ApiVersions;
import com.matfollow.shared.web.ClientIpResolver;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** 관리자 지정과 권한 목록(API 명세서 9.7, F-15). */
@RestController
class AdminsController {

  private final AdminService admins;
  private final PasskeyResetService passkeyResets;
  private final ClientIpResolver clientIps;

  AdminsController(
      AdminService admins, PasskeyResetService passkeyResets, ClientIpResolver clientIps) {
    this.admins = admins;
    this.passkeyResets = passkeyResets;
    this.clientIps = clientIps;
  }

  /** 역할. */
  record AdminRole(String code, String name) {}

  /**
   * 관리자 지정. {@code id}는 지정 번호(내부 번호, 문자열), {@code etag}는 해제할 때 {@code If-Match}로 보낸다(API 명세서 5장).
   */
  record Admin(
      String id,
      String publicId,
      String nickname,
      AdminRole role,
      Instant startsAt,
      @Nullable Instant endsAt,
      String etag) {}

  /** 관리자 목록. 몇 명뿐이라 한 쪽에 모두 준다. */
  record AdminList(List<Admin> items, String nextPageToken, int totalSize) {}

  /** 권한 이름 목록(API 명세서 10장). */
  record PermissionList(List<String> items, String nextPageToken) {}

  /** 끝나지 않은 관리자 지정. */
  @GetMapping(path = "/admin/admins", version = ApiVersions.V1)
  @RequiresPermission(Permission.ADMIN_READ)
  ResponseEntity<AdminList> listAdmins() {
    List<Admin> items = admins.list().stream().map(AdminsController::admin).toList();
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(new AdminList(items, "", items.size()));
  }

  /** 관리자 해제. 그 사람의 세션을 모두 지운다. 마지막 소유자는 422 {@code LAST_OWNER_REQUIRED}. */
  @PostMapping(path = "/admin/admins/{id}:revoke", version = ApiVersions.V1)
  @RequiresPermission(Permission.ADMIN_MANAGE)
  ResponseEntity<Admin> revokeAdmin(
      @PathVariable long id,
      @Parameter(in = ParameterIn.HEADER, description = "목록에서 받은 etag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      HttpServletRequest request) {
    OperatorProfile operator = CurrentOperator.require(request);
    AdminView revoked =
        admins.revoke(
            new Actor(operator.userId(), operator.publicId()),
            id,
            ifMatch,
            CurrentOperator.clientIp(request, clientIps));
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .eTag(revoked.etag())
        .body(admin(revoked));
  }

  /** 패스키 초기화 요청. */
  record PasskeyResetRequest(
      @Schema(description = "본인 확인 방법과 까닭(활동 기록에 남음)", example = "영상통화로 본인 확인")
          @NotBlank
          @Size(min = 1, max = 200)
          String reason) {}

  /** 패스키 초기화 결과. */
  record PasskeyReset(String publicId, int removedPasskeys, int notified) {}

  /**
   * 다른 운영자의 패스키를 모두 지우고 세션을 모두 끊는다(POL-AUTH-06 ②③). 별도 경로로 본인임을 확인한 뒤 사유와 함께 부른다. 운영 알림 받는 주소 모두에
   * 알림 메일이 간다. 자기 자신이거나 받는 주소가 없으면 422.
   */
  @PostMapping(path = "/admin/admins/{id}:resetPasskeys", version = ApiVersions.V1)
  @RequiresPermission(Permission.ADMIN_MANAGE)
  ResponseEntity<PasskeyReset> resetPasskeys(
      @PathVariable long id,
      @Parameter(in = ParameterIn.HEADER, description = "목록에서 받은 etag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      @Valid @RequestBody PasskeyResetRequest body,
      HttpServletRequest request) {
    OperatorProfile operator = CurrentOperator.require(request);
    var result =
        passkeyResets.resetByOwner(
            new Actor(operator.userId(), operator.publicId()),
            id,
            ifMatch,
            body.reason(),
            CurrentOperator.clientIp(request, clientIps));
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(new PasskeyReset(result.publicId(), result.removedPasskeys(), result.notified()));
  }

  /** 코드에 정의된 권한 이름. */
  @GetMapping(path = "/admin/permissions", version = ApiVersions.V1)
  @RequiresPermission(Permission.ROLE_READ)
  ResponseEntity<PermissionList> listPermissions() {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(new PermissionList(admins.permissions(), ""));
  }

  private static Admin admin(AdminView view) {
    return new Admin(
        Long.toString(view.id()),
        view.publicId(),
        view.nickname(),
        new AdminRole(view.roleCode(), view.roleName()),
        view.startsAt(),
        view.endsAt(),
        view.etag());
  }
}
