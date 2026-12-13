package com.rbac2.unified.service.ddd.application.permission;

import com.rbac2.unified.service.ddd.domain.model.Api;
import com.rbac2.unified.service.ddd.domain.model.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.model.Department;
import com.rbac2.unified.service.ddd.domain.model.Permission;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.model.PermissionDefinition;
import com.rbac2.unified.service.ddd.domain.model.PermissionType;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.ddd.domain.repository.ApiRepository;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.ddd.domain.repository.ManagementApiRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.ddd.domain.repository.UserRepository;
import com.rbac2.unified.service.port.department.result.DepartmentRefResult;
import com.rbac2.unified.service.port.permission.AuthorizationQueryUseCase;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.Application;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.AssignedRole;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.Endpoint;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.Grant;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.UserDetails;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult;
import com.rbac2.unified.service.port.shared.result.RoleRefResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 根据领域授权关系组装用户和角色的授权详情。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddAuthorizationQueryService implements AuthorizationQueryUseCase {
  private static final Set<String> ACCOUNT_DEFAULTS = Set.of("permission:viewOwn", "request:submit", "request:withdraw");

  private final UserRepository users;
  private final DepartmentRepository departments;
  private final RoleRepository roles;
  private final PermissionRepository permissions;
  private final BusinessApplicationRepository applications;
  private final ApiRepository apis;
  private final ManagementApiRepository managementApis;

  /** 只允许管理员查询管理范围内的用户。 */
  @Override
  @Transactional(readOnly = true)
  public UserDetails user(SessionUser actor, long userId) {
    actor.requireAdministrator();
    User user = requireUser(userId);
    if (user.getDepartmentId() == null) {
      throw new ManagementFailure(ManagementFailure.Reason.NOT_FOUND, "用户不存在。");
    }
    Department department = departments.loadTree().requireManagedDepartment(actor, user.getDepartmentId());
    return new UserDetails(new AuthorizationResult.User(userId, user.getUsername(), user.getName(),
        new DepartmentRefResult(department.getId(), department.getName()), user.getStatus().name()), details(user, true));
  }

  /** 本人授权页只展示当前生效的角色和权限。 */
  @Transactional(readOnly = true)
  public AuthorizationResult mine(long userId) {
    return details(requireUser(userId), false);
  }

  /** 角色详情包含直接与继承配置，包括因停用而暂未生效的条目。 */
  @Transactional(readOnly = true)
  public List<Application> role(long roleId) {
    return build(Set.of(roleId), true, false, true).applications();
  }

  private AuthorizationResult details(User user, boolean includeInactive) {
    return build(user.getRoleIds(), user.isActive(), user.isActive(), includeInactive);
  }

  /** 分别计算已配置与当前生效的角色和权限。 */
  private AuthorizationResult build(Set<Long> direct, boolean active, boolean addDefaults, boolean includeInactive) {
    List<Role> allRoles = roles.findAll();
    RoleHierarchy hierarchy = RoleHierarchy.of(allRoles);
    Map<Long, Role> byId = allRoles.stream().collect(Collectors.toMap(Role::getId, Function.identity()));
    Set<Long> configured = hierarchy.ancestorsIncluding(direct);
    Set<Long> enabled = active ? hierarchy.effectiveRoles(direct) : Set.of();
    Set<Long> inherited = inherited(hierarchy, direct, false);
    Set<Long> effectiveInherited = inherited(hierarchy, enabled.stream().filter(direct::contains)
        .collect(Collectors.toSet()), true);
    List<AssignedRole> roleRows = (includeInactive ? configured : enabled).stream().map(id ->
        new AssignedRole(id, hierarchy.nameOf(id), direct.contains(id), inherited.contains(id),
            effectiveInherited.contains(id), enabled.contains(id))).toList();

    PermissionCatalog catalog = permissions.loadCatalog();
    Map<Long, Set<Long>> saved = sources(configured, byId);
    Map<Long, Set<Long>> live = sources(enabled, byId);
    List<Application> apps = applications.findAll().stream().map(app ->
        grants(app, catalog, hierarchy, direct, saved, live, addDefaults, includeInactive))
        .filter(app -> !app.permissions().isEmpty()).toList();
    return new AuthorizationResult(roleRows, apps);
  }

  /** 按应用整理授权来源及关联接口。 */
  private Application grants(BusinessApplication app, PermissionCatalog catalog, RoleHierarchy hierarchy,
      Set<Long> direct, Map<Long, Set<Long>> saved, Map<Long, Set<Long>> live, boolean defaults, boolean inactive) {
    List<Permission> entries = catalog.permissionsIn(app.getId());
    Set<Long> available = catalog.activeIds(entries.stream().map(Permission::id).toList());
    List<Grant> grants = entries.stream().map(permission -> {
      long id = permission.id();
      boolean accountDefault = defaults && app.isPermissionCenter() && ACCOUNT_DEFAULTS.contains(permission.code());
      boolean effective = available.contains(id) && (accountDefault || live.containsKey(id));
      Set<Long> visible = effective ? live.getOrDefault(id, Set.of()) : saved.getOrDefault(id, Set.of());
      return new Grant(id, permission.name(), permission.code(), permission.type().name(), permission.parentId(),
          effective, visible.stream().filter(direct::contains).sorted()
              .map(roleId -> new RoleRefResult(roleId, hierarchy.nameOf(roleId))).toList(),
          visible.stream().filter(source -> !direct.contains(source)).sorted()
              .map(roleId -> new RoleRefResult(roleId, hierarchy.nameOf(roleId))).toList(),
          accountDefault, List.of());
    }).filter(grant -> grant.effective() || (inactive && saved.containsKey(grant.id()))).toList();
    if (grants.isEmpty()) {
      return new Application(app.getId(), app.getCode(), app.getName(), grants);
    }
    Map<Long, PermissionDefinition> definitions = permissions.findByApplication(app.getId()).stream()
        .collect(Collectors.toMap(PermissionDefinition::getId, Function.identity()));
    Map<Long, Api> endpoints = apis.findByApplication(app.getId()).stream().collect(Collectors.toMap(Api::getId, Function.identity()));
    return new Application(app.getId(), app.getCode(), app.getName(), grants.stream().map(grant ->
        new Grant(grant.id(), grant.name(), grant.code(), grant.type(), grant.parentId(), grant.effective(),
            grant.directSourceRoles(), grant.inheritedSourceRoles(), grant.accountDefault(), grant.type().equals(PermissionType.LOGIN.name())
                ? List.of(Endpoint.login())
                : definitions.get(grant.id()).getApiIds().stream().map(endpoints::get)
                    .map(api -> new Endpoint("BUSINESS", api.getOperationId(), api.getHttpMethod(), api.getPath(), api.getId()))
                    .toList())).toList());
  }

  private Set<Long> inherited(RoleHierarchy hierarchy, Set<Long> direct, boolean enabled) {
    return direct.stream().flatMap(id -> (enabled ? hierarchy.effectiveRoles(hierarchy.parentsOf(id))
        : hierarchy.ancestorsIncluding(hierarchy.parentsOf(id))).stream()).collect(Collectors.toSet());
  }

  private Map<Long, Set<Long>> sources(Set<Long> selected, Map<Long, Role> byId) {
    Map<Long, Set<Long>> sources = new TreeMap<>();
    for (Long id : selected) {
      for (Long permission : byId.get(id).getDirectPermissionIds()) {
        sources.computeIfAbsent(permission, key -> new TreeSet<>()).add(id);
      }
    }
    return sources;
  }

  private User requireUser(long id) {
    return users.findById(id).orElseThrow(() -> new ManagementFailure(ManagementFailure.Reason.NOT_FOUND, "用户不存在。"));
  }
}
