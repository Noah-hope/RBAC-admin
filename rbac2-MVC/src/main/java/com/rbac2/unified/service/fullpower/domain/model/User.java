package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.fullpower.domain.collaboration.LoginSessionDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.UserDependencies;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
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

  @Getter(AccessLevel.NONE)
  private transient UserDependencies dependencies;

  /** 由目录注入本次调用使用的协作者。 */
  public User attach(UserDependencies dependencies) {
    this.dependencies = dependencies;
    return this;
  }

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
        id, username, name, phone, passwordHash, departmentId, status, Set.copyOf(roleIds), null);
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
    return isActive() && app.isActive() && roles.effectivePermissions(roleIds, catalog).stream()
        .map(catalog::require).anyMatch(p -> p.belongsTo(app.getId()) && code.equals(p.getCode()));
  }

  /** 校验登录资格后签发单应用令牌，调用方持有明文用于响应。 */
  public LoginSession login(String password, BusinessApplication app, RoleHierarchy roles,
      PermissionCatalog catalog, Instant expiresAt) {
    if (!isActive() || !dependencies.hasher().matches(password, passwordHash)) {
      throw BusinessException.unauthenticated("账号或密码不正确");
    }
    if (!hasPermission(app, "application:login", roles, catalog)) {
      throw BusinessException.forbidden("无权登录目标应用");
    }
    LoginSession session = LoginSession.create(dependencies.tokens().issueToken(id, app.getCode(), expiresAt),
        id, app.getId(), expiresAt);
    dependencies.sessions().save(session);
    return session.attach(new LoginSessionDependencies(dependencies.sessions()));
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

  /** 保存最终状态，重新装配持久化后的聚合。 */
  public User save() {
    return dependencies.users().save(this).attach(dependencies);
  }

  /** 解除引用后删除。 */
  public void delete() {
    requireDeletable();
    dependencies.users().delete(this);
  }
}
