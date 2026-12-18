package com.rbac2.unified.service.ddd.application.user;

import com.rbac2.unified.service.ddd.application.role.PermissionGrantResultMapper;
import com.rbac2.unified.service.ddd.domain.model.Api;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule;
import com.rbac2.unified.service.ddd.domain.model.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.model.DepartmentTree;
import com.rbac2.unified.service.ddd.domain.model.Permission;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy.EffectivePermission;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.ddd.domain.repository.ApiRepository;
import com.rbac2.unified.service.ddd.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.ddd.domain.repository.LoginSessionRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.ddd.domain.repository.UserRepository;
import com.rbac2.unified.service.port.common.Authorization;
import com.rbac2.unified.service.port.common.CurrentIdentityGateway;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.common.PasswordHasher;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.user.UserUseCase;
import com.rbac2.unified.service.port.user.command.BatchAssignRolesCommand;
import com.rbac2.unified.service.port.user.command.CreateUserCommand;
import com.rbac2.unified.service.port.user.command.UpdateUserCommand;
import com.rbac2.unified.service.port.user.query.ListUsersQuery;
import com.rbac2.unified.service.port.user.query.PreviewMyAccessQuery;
import com.rbac2.unified.service.port.user.result.AccessPreviewResult;
import com.rbac2.unified.service.port.user.result.AssignmentResult;
import com.rbac2.unified.service.port.user.result.UserAuthorizationResult;
import com.rbac2.unified.service.port.user.result.UserAuthorizationResult.AssignedRole;
import com.rbac2.unified.service.port.user.result.UserResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 协调管理范围、用户聚合和角色分配，授权以整批变更后的状态为准。 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "ddd")
public class UserApplicationService implements UserUseCase {

  private final Authorization authorization;
  private final CurrentIdentityGateway identity;
  private final UserRepository users;
  private final DepartmentRepository departments;
  private final LoginSessionRepository sessions;
  private final PasswordHasher passwords;
  private final RoleRepository roles;
  private final AuthorizationRuleRepository rules;
  private final BusinessApplicationRepository applications;
  private final PermissionRepository permissions;
  private final ApiRepository apis;
  private final AuthorizationConstraints constraints;

  /** 在管理范围内按部门、直接角色、用户状态和关键词筛选。 */
  @Override
  public PageResult<UserResult> listUsers(ListUsersQuery query) {
    Long manager = managerDepartment("listUsers");
    DepartmentTree tree = new DepartmentTree(departments.findAll());
    Set<Long> scope = tree.subtreeOf(manager);
    if (query.departmentId() != null) {
      requireCovered(tree, manager, query.departmentId());
      scope = query.includeChildren() ? tree.subtreeOf(query.departmentId()) : Set.of(query.departmentId());
    }
    String keyword = Objects.toString(query.keyword(), "").toLowerCase(Locale.ROOT);
    List<User> matches = users.findByDepartmentIds(scope).stream()
        .filter(user -> query.status() == null || user.getStatus() == query.status())
        .filter(user -> query.roleId() == null || user.getRoleIds().contains(query.roleId()))
        .filter(user -> user.getUsername().toLowerCase(Locale.ROOT).contains(keyword)
            || user.getName().toLowerCase(Locale.ROOT).contains(keyword)).toList();
    long offset = Math.min(query.page() - 1, matches.size()) * query.pageSize();
    List<UserResult> items = matches.stream().skip(offset).limit(query.pageSize())
        .map(this::toResult).toList();
    return new PageResult<>(query.page(), query.pageSize(), matches.size(), items);
  }

  /** 在管理范围内创建未分配角色的用户。 */
  @Override
  @Transactional
  public UserResult createUser(CreateUserCommand command) {
    Long manager = managerDepartment("createUser");
    requireCovered(new DepartmentTree(departments.findAll()), manager, command.departmentId());
    requireAvailable(command.username(), null);
    User user = User.create(command.username(), command.name(), command.phone(),
        passwords.hash(command.initialPassword()), command.departmentId());
    return toResult(users.save(user));
  }

  /** 查询管理范围内的用户。 */
  @Override
  public UserResult getUser(Long userId) {
    return toResult(managedUser("getUser", userId));
  }

  /** 由用户聚合校验调出、调入部门并保留直接角色。 */
  @Override
  @Transactional
  public UserResult updateUser(Long userId, UpdateUserCommand command) {
    Long manager = managerDepartment("updateUser");
    User user = requireUser(userId);
    user.transferTo(command.departmentId(), manager, new DepartmentTree(departments.findAll()));
    requireAvailable(command.username(), userId);
    user.updateProfile(command.username(), command.name(), command.phone());
    return toResult(users.save(user));
  }

  /** 删除符合条件的用户及其所有会话。 */
  @Override
  @Transactional
  public void deleteUser(Long userId) {
    User user = managedUser("deleteUser", userId);
    user.requireDeletable();
    sessions.deleteByUserId(userId);
    users.delete(user);
  }

  /** 启停账号时重算角色占用。 */
  @Override
  @Transactional
  public UserResult changeUserStatus(Long userId, ResourceStatus status) {
    User user = managedUser("changeUserStatus", userId);
    if (user.getStatus() == status) {
      return toResult(user);
    }
    user.changeStatus(status);
    checkUserChanges(List.of(user));
    return toResult(users.save(user));
  }

  /** 替换用户的直接角色，停用角色仍可保留配置。 */
  @Override
  @Transactional
  public UserResult replaceUserRoles(Long userId, List<Long> roleIds) {
    User user = managedUser("replaceUserRoles", userId);
    Set<Long> desired = Set.copyOf(roleIds);
    requireRoles(desired);
    if (desired.equals(user.getRoleIds())) {
      return toResult(user);
    }
    user.replaceRoles(desired);
    checkUserChanges(List.of(user));
    return toResult(users.save(user));
  }

  /** 先逐人检查范围并形成候选结果，再统一校验并保存有变化的用户。 */
  @Override
  @Transactional
  public AssignmentResult batchAssignRoles(BatchAssignRolesCommand command) {
    Long manager = managerDepartment("batchAssignRoles");
    DepartmentTree tree = new DepartmentTree(departments.findAll());
    Set<Long> ids = Set.copyOf(command.roleIds());
    List<User> changed = new ArrayList<>();
    for (Long id : command.userIds()) {
      User user = requireUser(id);
      requireCovered(tree, manager, user.getDepartmentId());
      Set<Long> before = user.getRoleIds();
      switch (command.action()) {
        case GRANT -> user.grantRoles(ids);
        case REVOKE -> user.revokeRoles(ids);
      }
      if (!before.equals(user.getRoleIds())) {
        changed.add(user);
      }
    }
    requireRoles(ids);
    if (!changed.isEmpty()) {
      checkUserChanges(changed);
      changed.forEach(users::save);
    }
    return new AssignmentResult(changed.stream().map(User::getId).toList());
  }

  /** 管理者可以查看用户的全部配置及生效情况。 */
  @Override
  public UserAuthorizationResult getUserAuthorization(Long userId, Long applicationId) {
    return describeAuthorization(managedUser("getUserAuthorization", userId), applicationId, true);
  }

  /** 本人只查看生效的授权。 */
  @Override
  public UserAuthorizationResult getMyAuthorization(Long applicationId) {
    return describeAuthorization(currentUser(), applicationId, false);
  }

  /** 查询本人在目标应用的登录和接口访问资格。 */
  @Override
  public AccessPreviewResult previewMyAccess(PreviewMyAccessQuery query) {
    User user = currentUser();
    BusinessApplication app = applications.findByCode(query.applicationCode())
        .orElseThrow(() -> BusinessException.notFound("应用不存在"));
    RoleHierarchy hierarchy = new RoleHierarchy(roles.findAll());
    PermissionCatalog catalog = PermissionCatalog.forApplications(
        permissions.findByApplicationId(app.getId()), List.of(app));
    boolean login = user.hasPermission(app, Permission.LOGIN_CODE, hierarchy, catalog);
    Set<Long> effective = user.effectivePermissions(app, hierarchy, catalog);
    List<String> operations = apis.findByApplicationId(app.getId()).stream()
        .filter(api -> query.operationId() == null || query.operationId().equals(api.getOperationId()))
        .filter(api -> api.allows(app.getId(), effective))
        .map(Api::getOperationId).sorted().toList();
    return new AccessPreviewResult(login, operations);
  }

  /** 管理查询保留失效配置，本人查询只显示生效的角色与权限。 */
  private UserAuthorizationResult describeAuthorization(User user, Long applicationId, boolean management) {
    RoleHierarchy hierarchy = new RoleHierarchy(roles.findAll());
    List<AssignedRole> assigned = hierarchy.assignments(user).stream()
        .filter(item -> management || item.effective())
        .map(item -> new AssignedRole(item.id(), hierarchy.require(item.id()).getName(), item.direct(),
            management ? item.inherited() : item.inheritedEffective(), item.effective(), item.inheritedEffective()))
        .toList();
    Map<Long, BusinessApplication> apps = applications.findAll().stream()
        .collect(Collectors.toMap(BusinessApplication::getId, Function.identity()));
    if (applicationId != null && !apps.containsKey(applicationId)) {
      throw BusinessException.notFound("应用不存在");
    }
    PermissionCatalog catalog = PermissionCatalog.forApplications(permissions.findAll(), apps.values());
    List<EffectivePermission> grants = hierarchy
        .permissionSources(user.getRoleIds(), catalog, management, user.isActive()).stream()
        .filter(item -> applicationId == null || catalog.require(item.permissionId()).belongsTo(applicationId))
        .toList();
    List<Api> endpoints = applicationId == null ? apis.findAll() : apis.findByApplicationId(applicationId);
    return new UserAuthorizationResult(assigned,
        PermissionGrantResultMapper.toResults(grants, hierarchy, catalog, apps, endpoints));
  }

  /** 合并整批变更后的用户，再由领域服务检查用户角色约束。 */
  private void checkUserChanges(List<User> changes) {
    List<AuthorizationRule> active = rules.findAll().stream()
        .filter(rule -> rule.isActive() && rule.getTargetType() == TargetType.UR).toList();
    if (active.isEmpty()) {
      return;
    }
    Map<Long, User> candidates = users.findAll().stream()
        .collect(Collectors.toMap(User::getId, Function.identity()));
    changes.forEach(user -> candidates.put(user.getId(), user));
    RoleHierarchy hierarchy = new RoleHierarchy(roles.findAll());
    constraints.requireValidUserRoles(active, candidates.values(), hierarchy);
  }

  /** 先验证操作权限，再获取管理者当前所属部门。 */
  private Long managerDepartment(String operationId) {
    if (!authorization.canAccessApi(operationId)) {
      throw BusinessException.forbidden("无权执行该用户操作");
    }
    return currentUser().getDepartmentId();
  }

  private User managedUser(String operationId, Long id) {
    Long manager = managerDepartment(operationId);
    User user = requireUser(id);
    requireCovered(new DepartmentTree(departments.findAll()), manager, user.getDepartmentId());
    return user;
  }

  private void requireCovered(DepartmentTree tree, Long manager, Long target) {
    if (!tree.covers(manager, target)) {
      throw BusinessException.forbidden("超出用户管理范围");
    }
  }

  private User currentUser() {
    return requireUser(identity.currentIdentity().userId());
  }

  private User requireUser(Long id) {
    return users.findById(id).orElseThrow(() -> BusinessException.notFound("用户不存在"));
  }

  private void requireAvailable(String username, Long exceptId) {
    if (users.findByUsername(username).filter(user -> !user.getId().equals(exceptId)).isPresent()) {
      throw BusinessException.conflict("用户名已存在");
    }
  }

  private void requireRoles(Set<Long> ids) {
    if (!ids.isEmpty()) {
      RoleHierarchy hierarchy = new RoleHierarchy(roles.findAll());
      ids.forEach(hierarchy::require);
    }
  }

  private UserResult toResult(User user) {
    return new UserResult(user.getId(), user.getStatus(), user.getUsername(), user.getName(), user.getPhone(),
        user.getDepartmentId(), user.getRoleIds().stream().sorted().toList());
  }
}
