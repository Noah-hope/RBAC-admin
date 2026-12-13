package com.rbac2.unified.service.ddd.application.auth;

import com.rbac2.unified.service.ddd.domain.auth.ApplicationAdmission;
import com.rbac2.unified.service.port.auth.query.ApplicationAccessQuery;
import com.rbac2.unified.service.port.auth.result.ApplicationAccessResult;
import com.rbac2.unified.service.port.auth.result.ApplicationAccessResult.ApiOption;
import com.rbac2.unified.service.port.department.result.DepartmentRefResult;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.Application;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.AssignedRole;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.Endpoint;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.Grant;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.UserDetails;
import com.rbac2.unified.service.ddd.application.permission.RoleReferences;
import com.rbac2.unified.service.ddd.domain.api.Api;
import com.rbac2.unified.service.ddd.domain.api.ApiRepository;
import com.rbac2.unified.service.ddd.domain.app.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.app.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.department.Department;
import com.rbac2.unified.service.ddd.domain.department.DepartmentRepository;
import com.rbac2.unified.service.ddd.domain.permission.ManagementApiRepository;
import com.rbac2.unified.service.ddd.domain.permission.Permission;
import com.rbac2.unified.service.ddd.domain.permission.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.permission.PermissionDefinition;
import com.rbac2.unified.service.ddd.domain.permission.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.permission.PermissionType;
import com.rbac2.unified.service.ddd.domain.role.Role;
import com.rbac2.unified.service.ddd.domain.role.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.role.RoleRepository;
import com.rbac2.unified.service.ddd.domain.shared.DomainException;
import com.rbac2.unified.service.ddd.domain.user.User;
import com.rbac2.unified.service.ddd.domain.user.UserRepository;
import com.rbac2.unified.service.port.shared.result.PageResult;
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

/** 根据领域授权关系组装用户、角色以及应用访问资格。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class AuthorizationDetailsQuery {
  private static final Set<String> ACCOUNT_DEFAULTS = Set.of("permission:viewOwn", "request:submit", "request:withdraw");

  private final UserRepository users;
  private final DepartmentRepository departments;
  private final RoleRepository roles;
  private final PermissionRepository permissions;
  private final BusinessApplicationRepository applications;
  private final ApiRepository apis;
  private final ManagementApiRepository managementApis;

  /** 只允许管理员查询管理范围内的用户。 */
  @Transactional(readOnly = true)
  public UserDetails user(Operator actor, long userId) {
    actor.requireAdministrator();
    User user = requireUser(userId);
    if (user.getDepartmentId() == null) {
      throw new DomainException(DomainException.Reason.NOT_FOUND, "用户不存在。");
    }
    Department department = actor.requireManagedDepartment(departments.loadTree(), user.getDepartmentId());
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

  /** 预览目标应用登录权及某个已登记接口的访问资格。 */
  @Transactional(readOnly = true)
  public ApplicationAccessResult access(long userId, ApplicationAccessQuery query) {
    String code = query.applicationCode();
    String operationId = query.operationId();
    User user = requireUser(userId);
    BusinessApplication app = applications.findByCode(code).orElseThrow(() ->
        new DomainException(DomainException.Reason.NOT_FOUND, "应用不存在。"));
    PermissionCatalog catalog = permissions.loadCatalog();
    Set<Long> granted = catalog.activeIds(user.effectivePermissionIds(roles.loadHierarchy()));
    boolean canLogin = ApplicationAdmission.allows(app, catalog, granted);
    if (operationId != null) {
      boolean allowed = managementApis.findByOperationId(code, operationId)
          .map(api -> api.allows(granted)).orElseThrow(() ->
              new DomainException(DomainException.Reason.NOT_FOUND, "API未登记。"));
      return new ApplicationAccessResult(code, canLogin, null, operationId, canLogin && allowed);
    }
    int page = query.page();
    int pageSize = query.pageSize();
    List<Api> entries = apis.findByApplication(app.getId());
    return new ApplicationAccessResult(code, canLogin, new PageResult<>(entries.stream().skip((long) (page - 1) * pageSize)
        .limit(pageSize).map(api -> new ApiOption(api.getOperationId(), api.getHttpMethod())).toList(),
        page, pageSize, entries.size()), null, null);
  }

  private AuthorizationResult details(User user, boolean includeInactive) {
    return build(user.getRoleIds(), user.isActive(), user.isActive(), includeInactive);
  }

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
          effective, RoleReferences.listOf(hierarchy, visible.stream().filter(direct::contains).toList()),
          RoleReferences.listOf(hierarchy, visible.stream().filter(source -> !direct.contains(source)).toList()),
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
    return users.findById(id).orElseThrow(() -> new DomainException(DomainException.Reason.NOT_FOUND, "用户不存在。"));
  }
}
