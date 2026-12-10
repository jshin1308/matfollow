package com.matfollow.operation.application;

import com.matfollow.operation.Permission;
import com.matfollow.operation.application.AdminService.Actor;
import com.matfollow.operation.persistence.AdminAuditLogEntry;
import com.matfollow.operation.persistence.AdminAuditLogMapper;
import com.matfollow.operation.persistence.RoleMapper;
import com.matfollow.operation.persistence.RoleRow;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.web.Etags;
import java.net.InetAddress;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * 역할과 권한 연결(F-15, API 명세서 9.7). 권한 이름의 원본은 {@link Permission}이고, 소유자는 코드에서 모든 권한을 가진다.
 *
 * <ul>
 *   <li>기본 역할({@code is_system})은 지울 수 없고, 소유자의 권한은 바꿀 수 없다(422 {@code SYSTEM_ROLE_IMMUTABLE}).
 *   <li>쓰는 역할(끝나지 않은 관리자 지정이나 대기 중인 초대가 있음)은 지울 수 없다(409).
 *   <li>권한을 더하면 활동 기록 {@code grant}, 빼면 {@code revoke}. 만들기·고치기·지우기는 {@code create}·{@code
 *       edit}·{@code delete}. {@code detail}은 {@code {before, after}}(상세 설계서 F-16).
 * </ul>
 */
@Service
public class RoleService {

  private final RoleMapper roles;
  private final AdminAuditLogMapper auditLogs;
  private final JsonMapper jsonMapper;

  public RoleService(RoleMapper roles, AdminAuditLogMapper auditLogs, JsonMapper jsonMapper) {
    this.roles = roles;
    this.auditLogs = auditLogs;
    this.jsonMapper = jsonMapper;
  }

  /** 역할 한 개. {@code etag}는 고칠 때 {@code If-Match}로 보낸다. */
  public record RoleView(
      String code,
      String name,
      @Nullable String description,
      boolean system,
      List<String> permissions,
      String etag) {}

  /** 지우지 않은 역할. */
  @Transactional(readOnly = true)
  public List<RoleView> list() {
    return roles.findRoles().stream().map(this::view).toList();
  }

  /** 권한 없는 새 역할을 만든다. 코드가 이미 있으면(지운 역할 포함) 409 {@code ALREADY_EXISTS}. */
  @Transactional
  public RoleView create(
      Actor actor, String code, String name, @Nullable String description, InetAddress clientIp) {
    if (roles.insertRole(code, name, description, actor.userId()) == 0) {
      throw new ApiException(ProblemCode.ALREADY_EXISTS, "이미 있는 역할 코드입니다: " + code);
    }
    audit(actor, "create", code, null, Map.of("name", name), clientIp);
    return view(roles.lockRole(code).orElseThrow());
  }

  /**
   * 바꿀 값. {@code name}이 null이면 그대로. {@code descriptionSet}이 false면 설명은 그대로, true면 {@code
   * description}(null은 지움)으로.
   */
  public record RoleChange(
      @Nullable String name, boolean descriptionSet, @Nullable String description) {}

  /** 이름과 설명을 바꾼다. 바뀐 것이 없으면 아무것도 쓰지 않는다. */
  @Transactional
  public RoleView update(
      Actor actor, String code, @Nullable String ifMatch, RoleChange change, InetAddress clientIp) {
    RoleRow current = lock(code, ifMatch);
    String name = (change.name() != null) ? change.name() : current.name();
    String description = change.descriptionSet() ? change.description() : current.description();
    Map<String, @Nullable Object> before = new LinkedHashMap<>();
    Map<String, @Nullable Object> after = new LinkedHashMap<>();
    if (!current.name().equals(name)) {
      before.put("name", current.name());
      after.put("name", name);
    }
    if (!Objects.equals(current.description(), description)) {
      before.put("description", current.description());
      after.put("description", description);
    }
    if (after.isEmpty()) {
      return view(current);
    }
    roles.updateRole(code, name, description, actor.userId());
    audit(actor, "edit", code, before, after, clientIp);
    return view(roles.lockRole(code).orElseThrow());
  }

  /**
   * 역할의 권한 연결을 통째로 바꾼다. 겹친 이름은 하나로 친다. 코드에 없는 이름이면 400 {@code UNKNOWN_PERMISSION}, 소유자면 422 {@code
   * SYSTEM_ROLE_IMMUTABLE}.
   */
  @Transactional
  public RoleView replacePermissions(
      Actor actor,
      String code,
      @Nullable String ifMatch,
      Collection<String> requested,
      InetAddress clientIp) {
    for (String permission : requested) {
      if (Permission.fromValue(permission).isEmpty()) {
        throw new ApiException(ProblemCode.UNKNOWN_PERMISSION, "없는 권한 이름입니다: " + permission);
      }
    }
    RoleRow current = lock(code, ifMatch);
    if (Permission.OWNER_ROLE.equals(code)) {
      throw new ApiException(ProblemCode.SYSTEM_ROLE_IMMUTABLE, "소유자의 권한은 바꿀 수 없습니다.");
    }
    TreeSet<String> before = new TreeSet<>(roles.findPermissions(code));
    TreeSet<String> after = new TreeSet<>(requested);
    TreeSet<String> added = new TreeSet<>(after);
    added.removeAll(before);
    TreeSet<String> removed = new TreeSet<>(before);
    removed.removeAll(after);
    if (added.isEmpty() && removed.isEmpty()) {
      return view(current);
    }
    if (!added.isEmpty()) {
      roles.insertPermissions(code, added, actor.userId());
      audit(
          actor,
          "grant",
          code,
          Map.of("permissions", before),
          Map.of("permissions", after),
          clientIp);
    }
    if (!removed.isEmpty()) {
      roles.deletePermissions(code, removed);
      audit(
          actor,
          "revoke",
          code,
          Map.of("permissions", before),
          Map.of("permissions", after),
          clientIp);
    }
    roles.touchRole(code, actor.userId());
    return view(roles.lockRole(code).orElseThrow());
  }

  /** 역할에 삭제 표시를 한다. 기본 역할이면 422, 쓰는 역할이면 409. */
  @Transactional
  public void delete(Actor actor, String code, @Nullable String ifMatch, InetAddress clientIp) {
    RoleRow current = lock(code, ifMatch);
    if (current.system()) {
      throw new ApiException(ProblemCode.SYSTEM_ROLE_IMMUTABLE, "기본 역할은 지울 수 없습니다.");
    }
    if (roles.countRoleUse(code) > 0) {
      throw new ApiException(
          ProblemCode.STATE_CONFLICT, "이 역할을 쓰는 운영자나 대기 중인 초대가 있습니다. 먼저 바꾸거나 취소하세요.");
    }
    roles.markDeleted(code, actor.userId());
    audit(actor, "delete", code, Map.of("name", current.name()), null, clientIp);
  }

  private RoleRow lock(String code, @Nullable String ifMatch) {
    RoleRow current =
        roles
            .lockRole(code)
            .orElseThrow(() -> new ApiException(ProblemCode.NOT_FOUND, "역할을 찾을 수 없습니다."));
    Etags.requireMatch(ifMatch, view(current).etag());
    return current;
  }

  private void audit(
      Actor actor,
      String action,
      String code,
      @Nullable Map<String, ?> before,
      @Nullable Map<String, ?> after,
      InetAddress clientIp) {
    Map<String, @Nullable Object> detail = new LinkedHashMap<>();
    detail.put("before", before);
    detail.put("after", after);
    auditLogs.insert(
        new AdminAuditLogEntry(
            actor.userId(),
            action,
            "roles",
            code,
            null,
            clientIp.getHostAddress(),
            null,
            jsonMapper.writeValueAsString(detail)));
  }

  private RoleView view(RoleRow row) {
    List<String> permissions =
        Permission.OWNER_ROLE.equals(row.code())
            ? Arrays.stream(Permission.values()).map(Permission::value).sorted().toList()
            : roles.findPermissions(row.code());
    return new RoleView(
        row.code(),
        row.name(),
        row.description(),
        row.system(),
        permissions,
        Etags.of("roles", row.code(), row.updatedAt(), row.name(), String.join(",", permissions)));
  }
}
