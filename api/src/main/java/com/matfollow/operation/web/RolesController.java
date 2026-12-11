package com.matfollow.operation.web;

import com.matfollow.operation.application.AdminService.Actor;
import com.matfollow.operation.application.OperatorProfile;
import com.matfollow.operation.application.RoleService;
import com.matfollow.operation.application.RoleService.RoleView;
import com.matfollow.operation.security.CurrentOperator;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.security.Permission;
import com.matfollow.shared.security.RequiresPermission;
import com.matfollow.shared.web.ApiVersions;
import com.matfollow.shared.web.ClientIpResolver;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** 역할과 권한 연결(API 명세서 9.7, F-15). */
@RestController
class RolesController {

  /** JSON Merge Patch(RFC 7396). */
  static final String MERGE_PATCH = "application/merge-patch+json";

  private static final int NAME_MAX = 50;
  private static final int DESCRIPTION_MAX = 200;

  private final RoleService roles;
  private final ClientIpResolver clientIps;

  RolesController(RoleService roles, ClientIpResolver clientIps) {
    this.roles = roles;
    this.clientIps = clientIps;
  }

  /** 역할. 소유자({@code owner})의 {@code permissions}는 코드에 정의된 모든 권한이다. */
  record Role(
      String code,
      String name,
      @Nullable String description,
      @Schema(description = "기본 역할이면 true. 지울 수 없다") boolean system,
      List<String> permissions,
      String etag) {}

  /** 역할 목록. 몇 개뿐이라 한 쪽에 모두 준다. */
  record RoleList(List<Role> items, String nextPageToken, int totalSize) {}

  /** 역할 만들기. */
  record RoleRequest(
      @Schema(description = "역할 코드(영문 소문자와 _). 바꿀 수 없다", example = "editor")
          @NotBlank
          @Pattern(regexp = "^[a-z_]{1,30}$")
          String code,
      @Schema(example = "편집자") @NotBlank @Size(min = 1, max = NAME_MAX) String name,
      @Size(min = 1, max = DESCRIPTION_MAX) @Nullable String description) {}

  /** 역할 고치기(JSON Merge Patch). 빠진 필드는 그대로, {@code description: null}은 설명을 지운다. */
  record RolePatch(
      @Schema(minLength = 1, maxLength = NAME_MAX) @Nullable String name,
      @Schema(minLength = 1, maxLength = DESCRIPTION_MAX) @Nullable String description) {}

  /** 권한 연결 바꾸기. */
  record RolePermissions(
      @Schema(description = "권한 이름 목록(GET /admin/permissions). 겹친 이름은 하나로 친다")
          @NotNull
          @Size(max = 200)
          List<@NotBlank String> permissions) {}

  @GetMapping(path = "/admin/roles", version = ApiVersions.V1)
  @RequiresPermission(Permission.ROLE_READ)
  ResponseEntity<RoleList> listRoles() {
    List<Role> items = roles.list().stream().map(RolesController::role).toList();
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(new RoleList(items, "", items.size()));
  }

  /** 권한 없는 새 역할을 만든다. 코드가 이미 있으면 409 {@code ALREADY_EXISTS}. */
  @PostMapping(path = "/admin/roles", version = ApiVersions.V1)
  @ResponseStatus(HttpStatus.CREATED)
  @RequiresPermission(Permission.ROLE_MANAGE)
  ResponseEntity<Role> createRole(
      @Valid @RequestBody RoleRequest body, HttpServletRequest request) {
    RoleView created =
        roles.create(
            actor(request), body.code(), body.name(), body.description(), clientIp(request));
    return ResponseEntity.created(URI.create(request.getRequestURI() + "/" + created.code()))
        .cacheControl(CacheControl.noStore())
        .eTag(created.etag())
        .body(role(created));
  }

  /** 이름과 설명을 고친다(JSON Merge Patch). */
  @PatchMapping(path = "/admin/roles/{code}", version = ApiVersions.V1, consumes = MERGE_PATCH)
  @RequiresPermission(Permission.ROLE_MANAGE)
  ResponseEntity<Role> updateRole(
      @PathVariable String code,
      @Parameter(in = ParameterIn.HEADER, description = "목록에서 받은 etag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              content =
                  @Content(
                      mediaType = MERGE_PATCH,
                      schema = @Schema(implementation = RolePatch.class)))
          @RequestBody
          JsonNode patch,
      HttpServletRequest request) {
    RoleView updated =
        roles.update(actor(request), code, ifMatch, roleChange(patch), clientIp(request));
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .eTag(updated.etag())
        .body(role(updated));
  }

  /**
   * 권한 연결을 통째로 바꾼다. 없는 이름이면 400 {@code UNKNOWN_PERMISSION}, 소유자면 422 {@code SYSTEM_ROLE_IMMUTABLE}.
   */
  @PutMapping(path = "/admin/roles/{code}/permissions", version = ApiVersions.V1)
  @RequiresPermission(Permission.ROLE_MANAGE)
  ResponseEntity<Role> replaceRolePermissions(
      @PathVariable String code,
      @Parameter(in = ParameterIn.HEADER, description = "목록에서 받은 etag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      @Valid @RequestBody RolePermissions body,
      HttpServletRequest request) {
    RoleView updated =
        roles.replacePermissions(
            actor(request), code, ifMatch, body.permissions(), clientIp(request));
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .eTag(updated.etag())
        .body(role(updated));
  }

  /** 역할을 지운다(삭제 표시). 기본 역할이면 422, 쓰는 역할이면 409. */
  @DeleteMapping(path = "/admin/roles/{code}", version = ApiVersions.V1)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permission.ROLE_MANAGE)
  ResponseEntity<Void> deleteRole(
      @PathVariable String code,
      @Parameter(in = ParameterIn.HEADER, description = "목록에서 받은 etag", required = true)
          @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
          @Nullable String ifMatch,
      HttpServletRequest request) {
    roles.delete(actor(request), code, ifMatch, clientIp(request));
    return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
  }

  /**
   * Merge Patch 본문을 바꿀 값으로 읽는다: 빠진 필드는 그대로, {@code description: null}은 지움. 글자는 1자 이상 최대 길이 이하. 아는
   * 필드 밖의 이름이나 {@code name: null}은 400 {@code VALIDATION_FAILED}.
   */
  private static RoleService.RoleChange roleChange(JsonNode patch) {
    if (!patch.isObject()) {
      throw invalid("본문은 JSON 객체여야 합니다.");
    }
    for (String field : patch.propertyNames()) {
      if (!field.equals("name") && !field.equals("description")) {
        throw invalid("고칠 수 없는 필드입니다: " + field);
      }
    }
    JsonNode description = patch.get("description");
    return new RoleService.RoleChange(
        patch.has("name") ? text(patch.get("name"), "name", NAME_MAX) : null,
        patch.has("description"),
        (description == null || description.isNull())
            ? null
            : text(description, "description", DESCRIPTION_MAX));
  }

  private static String text(JsonNode value, String field, int max) {
    if (!value.isString() || value.asString().isBlank() || value.asString().length() > max) {
      throw invalid(field + "는 1자 이상 " + max + "자 이하 글자여야 합니다.");
    }
    return value.asString();
  }

  private static ApiException invalid(String detail) {
    return new ApiException(ProblemCode.VALIDATION_FAILED, detail);
  }

  private static Actor actor(HttpServletRequest request) {
    OperatorProfile operator = CurrentOperator.require(request);
    return new Actor(operator.userId(), operator.publicId());
  }

  private java.net.InetAddress clientIp(HttpServletRequest request) {
    return CurrentOperator.clientIp(request, clientIps);
  }

  private static Role role(RoleView view) {
    return new Role(
        view.code(),
        view.name(),
        view.description(),
        view.system(),
        view.permissions(),
        view.etag());
  }
}
