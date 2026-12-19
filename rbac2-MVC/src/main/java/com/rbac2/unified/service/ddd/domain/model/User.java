package com.rbac2.unified.service.ddd.domain.model;

import com.rbac2.unified.service.port.auth.TokenService;
import com.rbac2.unified.service.port.common.PasswordHasher;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** 用户聚合根。 */
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class User {
  private final Long id;
  private String username;
  private String name;
  private String phone;
  private final String passwordHash;
  private Long departmentId;
  private ResourceStatus status;
  private Set<Long> roleIds;

  /** 从持久化状态恢复。 */
  public static User restore(
      Long id,
      String username,
      String name,
      String phone,
      String passwordHash,
      Long departmentId,
      ResourceStatus status,
      Set<Long> roleIds) {
    return new User(
        id, username, name, phone, passwordHash, departmentId, status, Set.copyOf(roleIds));
  }

  /** 创建账号，密码由调用方通过密码端口处理。 */
  public static User create(String username, String name, String phone, String passwordHash, Long departmentId) {
    return restore(null, username, name, phone, passwordHash, departmentId, ResourceStatus.ACTIVE, Set.of());
  }

  /** 更新基本信息。 */
  public void updateProfile(String username, String name, String phone) {
    this.username = username;
    this.name = name;
    this.phone = phone;
  }

  /** 调动不改变角色，两端均需处于管理范围。 */
  public void transferTo(Long target, Long managerDepartment, DepartmentTree tree) {
    if (!tree.covers(managerDepartment, departmentId, target)) {
      throw BusinessException.forbidden("调动超出部门管理范围");
    }
    departmentId = target;
  }

  /** 替换直接角色。 */
  public void replaceRoles(Set<Long> ids) {
    roleIds = Set.copyOf(ids);
  }

  /** 保留已有角色并增加指定项。 */
  public void grantRoles(Set<Long> ids) {
    Set<Long> next = new HashSet<>(roleIds);
    next.addAll(ids);
    replaceRoles(next);
  }

  /** 撤销指定直接角色。 */
  public void revokeRoles(Set<Long> ids) {
    Set<Long> next = new HashSet<>(roleIds);
    next.removeAll(ids);
    replaceRoles(next);
  }

  /** 按应用和权限标识判断最终权限。 */
  public boolean hasPermission(BusinessApplication app, String code, RoleHierarchy roles, PermissionCatalog catalog) {
    return effectivePermissions(app, roles, catalog).stream()
        .anyMatch(id -> code.equals(catalog.require(id).getCode()));
  }

  /** 单项鉴权和接口列表使用同一组应用内有效权限。 */
  public Set<Long> effectivePermissions(BusinessApplication app, RoleHierarchy roles, PermissionCatalog catalog) {
    if (!isActive() || !app.isActive()) {
      return Set.of();
    }
    return roles.effectivePermissions(roleIds, catalog).stream()
        .filter(id -> catalog.require(id).belongsTo(app.getId()))
        .collect(Collectors.toUnmodifiableSet());
  }

  /** 按目标应用的有效权限筛选可调用接口，按接口标识排序。 */
  public List<String> allowedOperations(BusinessApplication app, RoleHierarchy roles, PermissionCatalog catalog,
      List<Api> endpoints) {
    Set<Long> effective = effectivePermissions(app, roles, catalog);
    return endpoints.stream().filter(api -> api.allows(app.getId(), effective))
        .map(Api::getOperationId).sorted().toList();
  }

  /** 校验登录资格后签发单应用令牌，调用方持有明文用于响应。 */
  public LoginSession login(String password, BusinessApplication app, RoleHierarchy roles,
      PermissionCatalog catalog, PasswordHasher hasher, TokenService tokens, Instant expiresAt) {
    if (!hasher.matches(password, passwordHash)) {
      throw BusinessException.unauthenticated("账号或密码不正确");
    }
    if (app == null || !hasPermission(app, Permission.LOGIN_CODE, roles, catalog)) {
      throw BusinessException.forbidden("无权登录目标应用");
    }
    return LoginSession.create(tokens.issueToken(id, app.getCode(), expiresAt), id, app.getId(), expiresAt);
  }

  /** 删除前须解除全部直接角色。 */
  public void requireDeletable() {
    if (!roleIds.isEmpty()) {
      throw BusinessException.conflict("请先解除用户角色");
    }
  }

  /** 判断是否启用。 */
  public boolean isActive() {
    return status == ResourceStatus.ACTIVE;
  }

  /** 更新启停状态。 */
  public void changeStatus(ResourceStatus status) {
    this.status = status;
  }
}
