package com.rbac2.unified.service.ddd.domain.model;

import com.rbac2.unified.service.port.auth.TokenService;
import com.rbac2.unified.service.port.common.PasswordHasher;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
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
  private String passwordHash;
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

  /** 按状态和直接角色筛选，关键字忽略大小写匹配账号或姓名。 */
  public boolean matchesQuery(ResourceStatus requestedStatus, Long directRoleId, String keyword) {
    if (requestedStatus != null && status != requestedStatus) {
      return false;
    }
    if (directRoleId != null && !roleIds.contains(directRoleId)) {
      return false;
    }
    if (keyword == null || keyword.isEmpty()) {
      return true;
    }
    String normalized = keyword.toLowerCase(Locale.ROOT);
    return username.toLowerCase(Locale.ROOT).contains(normalized)
        || name.toLowerCase(Locale.ROOT).contains(normalized);
  }

  /** 更新基本信息。 */
  public void updateProfile(String username, String name, String phone) {
    this.username = username;
    this.name = name;
    this.phone = phone;
  }

  /** 使用已生成的密码摘要替换原摘要。 */
  public void changePassword(String passwordHash) {
    this.passwordHash = passwordHash;
  }

  /** 调动不改变角色，两端均需处于管理范围。 */
  public void transferTo(Long target, Long managerDepartment, DepartmentTree tree) {
    if (!tree.covers(managerDepartment, departmentId, target)) {
      throw BusinessException.forbidden("调动超出部门管理范围");
    }
    departmentId = target;
  }

  /** 全量替换直接角色，返回角色集合是否实际发生变化。 */
  public boolean replaceRoles(Set<Long> ids) {
    if (roleIds.equals(ids)) {
      return false;
    }
    roleIds = Set.copyOf(ids);
    return true;
  }

  /** 保留已有直接角色，返回是否新增了角色。 */
  public boolean grantRoles(Set<Long> ids) {
    Set<Long> next = new HashSet<>(roleIds);
    next.addAll(ids);
    return replaceRoles(next);
  }

  /** 撤销指定直接角色，返回是否实际撤销了角色。 */
  public boolean revokeRoles(Set<Long> ids) {
    Set<Long> next = new HashSet<>(roleIds);
    next.removeAll(ids);
    return replaceRoles(next);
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

  /** 登录与访问预览共用目标应用的登录资格判断。 */
  public boolean canLogin(BusinessApplication app, RoleHierarchy roles, PermissionCatalog catalog) {
    return app != null && hasPermission(app, Permission.LOGIN_CODE, roles, catalog);
  }

  /** 列出目标应用的全部可调用接口，按接口标识排序。 */
  public List<String> allowedOperations(BusinessApplication app, RoleHierarchy roles, PermissionCatalog catalog,
      List<Api> endpoints) {
    return allowedOperations(app, roles, catalog, endpoints, null);
  }

  /** 按有效权限独立判断接口访问资格，指定接口标识时只返回匹配项。 */
  public List<String> allowedOperations(BusinessApplication app, RoleHierarchy roles, PermissionCatalog catalog,
      List<Api> endpoints, String operationId) {
    Set<Long> effective = effectivePermissions(app, roles, catalog);
    return endpoints.stream()
        .filter(api -> operationId == null || operationId.equals(api.getOperationId()))
        .filter(api -> api.allows(app.getId(), effective))
        .map(Api::getOperationId)
        .sorted()
        .toList();
  }

  /** 【GRASP 13.2 创建者】登录校验通过后，用户用自身编号、目标应用、令牌和到期时间创建会话。应用服务保存会话并返回明文令牌。 */
  public LoginSession login(String password, BusinessApplication app, RoleHierarchy roles,
      PermissionCatalog catalog, PasswordHasher hasher, TokenService tokens, Instant expiresAt) {
    if (!hasher.matches(password, passwordHash)) {
      throw BusinessException.unauthenticated("账号或密码不正确");
    }
    if (!canLogin(app, roles, catalog)) {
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

  /** 更新启停状态，返回状态是否实际发生变化。 */
  public boolean changeStatus(ResourceStatus status) {
    if (this.status == status) {
      return false;
    }
    this.status = status;
    return true;
  }
}
