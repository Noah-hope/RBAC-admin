package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.fullpower.domain.collaboration.UserDependencies;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.user.AssignmentAction;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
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

  /** 【GRASP 13.2 创建者】登录校验通过后，用户用自身编号、目标应用、令牌和到期时间创建会话并自行保存。应用服务返回明文令牌。 */
  public LoginSession login(String password, BusinessApplication app, RoleHierarchy roles,
      PermissionCatalog catalog, Instant expiresAt) {
    if (!dependencies.hasher().matches(password, passwordHash)) {
      throw BusinessException.unauthenticated("账号或密码不正确");
    }
    if (!canLogin(app, roles, catalog)) {
      throw BusinessException.forbidden("无权登录目标应用");
    }
    LoginSession session = LoginSession.create(dependencies.tokens().issueToken(id, app.getCode(), expiresAt),
        id, app.getId(), expiresAt);
    dependencies.sessions().save(session);
    return session;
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

  /** 管理者通过当前的部门位置确定可见范围。 */
  public Set<Long> managedDepartments(Long target, boolean includeChildren) {
    DepartmentTree tree = new DepartmentTree(dependencies.departments().findAll());
    if (target == null) {
      return tree.subtreeOf(departmentId);
    }
    requireCovered(tree, target);
    return includeChildren ? tree.subtreeOf(target) : Set.of(target);
  }

  /** 校验目标部门范围和用户名唯一性。 */
  public void requireCanCreateUser(String username, Long targetDepartmentId) {
    requireCovered(new DepartmentTree(dependencies.departments().findAll()), targetDepartmentId);
    requireAvailable(username, null);
  }

  /** 仅允许查询管理范围内的用户。 */
  public User viewUser(Long userId) {
    User target = requireUser(userId);
    requireCovered(new DepartmentTree(dependencies.departments().findAll()), target.departmentId);
    return target;
  }

  /** 管理者修改目标用户资料，校验调动范围后将密码与其他资料一起保存。 */
  public User reviseAccount(Long userId, String username, String name, String phone, Long department,
      String password) {
    User target = requireUser(userId);
    target.transferTo(department, departmentId, new DepartmentTree(dependencies.departments().findAll()));
    requireAvailable(username, userId);
    target.updateProfile(username, name, phone);
    if (password != null) {
      target.changePassword(password);
    }
    return target.save();
  }

  /** 目标用户通过已装配的密码处理器更新自己的密码摘要。 */
  private void changePassword(String password) {
    passwordHash = dependencies.hasher().hash(password);
  }

  /** 删除用户时注销其全部应用会话。 */
  public void deleteAccount(Long userId) {
    User target = viewUser(userId);
    target.requireDeletable();
    dependencies.sessions().deleteByUserId(userId);
    dependencies.users().delete(target);
  }

  /** 管理者启停账号时按候选状态重算角色占用。 */
  public User changeAccountStatus(Long userId, ResourceStatus status) {
    User target = viewUser(userId);
    if (target.status == status) {
      return target;
    }
    target.changeStatus(status);
    validateChanges(List.of(target));
    return target.save();
  }

  /** 替换指定用户的直接角色。 */
  public User assignRoles(Long userId, Set<Long> desired) {
    User target = viewUser(userId);
    requireRoles(desired);
    if (desired.equals(target.roleIds)) {
      return target;
    }
    target.replaceRoles(desired);
    validateChanges(List.of(target));
    return target.save();
  }

  /** 逐人检查管理范围，整批校验最终授权后只保存实际发生变化的用户。 */
  public List<Long> batchAssignRoles(List<Long> userIds, Set<Long> ids, AssignmentAction action) {
    DepartmentTree tree = new DepartmentTree(dependencies.departments().findAll());
    List<User> changed = new ArrayList<>();
    for (Long userId : userIds) {
      User target = requireUser(userId);
      requireCovered(tree, target.departmentId);
      Set<Long> before = target.roleIds;
      switch (action) {
        case GRANT -> target.grantRoles(ids);
        case REVOKE -> target.revokeRoles(ids);
      }
      if (!before.equals(target.roleIds)) {
        changed.add(target);
      }
    }
    requireRoles(ids);
    if (!changed.isEmpty()) {
      validateChanges(changed);
      changed.forEach(User::save);
    }
    return changed.stream().map(User::getId).toList();
  }

  /** 用整批候选用户替换原配置，保持每个用户只统计一次。 */
  private void validateChanges(List<User> changes) {
    List<AuthorizationRule> active = dependencies.rules().findAll().stream()
        .filter(rule -> rule.appliesTo(TargetType.UR)).toList();
    if (active.isEmpty()) {
      return;
    }
    Map<Long, User> candidates = dependencies.users().findAll().stream()
        .collect(Collectors.toMap(User::getId, Function.identity()));
    changes.forEach(user -> candidates.put(user.getId(), user));
    RoleHierarchy hierarchy = new RoleHierarchy(dependencies.roles().findAll());
    dependencies.constraints().requireValidUserRoles(active, candidates.values(), hierarchy);
  }

  private void requireCovered(DepartmentTree tree, Long target) {
    if (!tree.covers(departmentId, target)) {
      throw BusinessException.forbidden("超出用户管理范围");
    }
  }

  private User requireUser(Long userId) {
    return dependencies.users().findById(userId)
        .orElseThrow(() -> BusinessException.notFound("用户不存在")).attach(dependencies);
  }

  private void requireAvailable(String username, Long exceptId) {
    if (dependencies.users().findByUsername(username).filter(user -> !user.getId().equals(exceptId)).isPresent()) {
      throw BusinessException.conflict("用户名已存在");
    }
  }

  private void requireRoles(Set<Long> ids) {
    if (!ids.isEmpty()) {
      RoleHierarchy hierarchy = new RoleHierarchy(dependencies.roles().findAll());
      ids.forEach(hierarchy::require);
    }
  }

  /** 保存自身并为仓储返回的用户重新装配协作者。 */
  public User save() {
    return dependencies.users().save(this).attach(dependencies);
  }
}
