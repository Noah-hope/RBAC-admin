package com.rbac2.unified.service.structured.permission;

import static com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication.PERMISSION_CENTER;
import static com.rbac2.unified.infrastructure.persistence.entity.UserAccount.ACTIVE;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.infrastructure.persistence.JpaAuthorizationGraph.Graph;
import com.rbac2.unified.infrastructure.persistence.entity.*;
import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.service.port.auth.gateway.ProfileProtection;
import com.rbac2.unified.service.port.auth.gateway.UserRoleIntegrity;
import com.rbac2.unified.service.port.department.result.DepartmentRefResult;
import com.rbac2.unified.service.port.permission.AuthorizationQueryUseCase;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.*;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import com.rbac2.unified.service.structured.api.StructuredApiService;
import com.rbac2.unified.service.structured.department.StructuredDepartmentService;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 复用角色权限图，组装直接、继承和保留配置。 */
@Service
@Profile("structured")
@RequiredArgsConstructor
public class StructuredAuthorizationQueryService implements AuthorizationQueryUseCase {
  private final UserMapper users;
  private final UserRoleMapper assignments;
  private final StructuredDepartmentService departments;
  private final StructuredRolePermissionService permissions;
  private final StructuredApiService apis;
  private final ProfileProtection<UserAccount> protection;
  private final UserRoleIntegrity<UserAccount> integrity;

  /** 返回管理范围内的账号与授权配置。 */
  @Override
  @Transactional(readOnly = true)
  public UserDetails user(SessionUser actor, long userId) {
    UserAccount user = requireUser(userId);
    if (user.getDepartmentId() == null) {
      throw new ManagementFailure(NOT_FOUND, "用户不存在。");
    }
    Department department = departments.requireManagedDepartment(actor, user.getDepartmentId());
    return new UserDetails(new User(userId, user.getUsername(), protection.name(user),
        new DepartmentRefResult(department.getId(), department.getName()), user.getStatus()),
        snapshot(user, true));
  }

  /** 我的权限只返回当前生效配置。 */
  public AuthorizationResult mine(long userId) {
    return snapshot(requireUser(userId), false);
  }

  /** 角色详情按该角色直接配置与可达父角色区分来源。 */
  public List<Application> role(Graph graph, long roleId) {
    return applications(graph, Set.of(roleId), permissions.ancestors(graph, List.of(roleId)),
        permissions.enabledAncestors(graph, List.of(roleId)), false, true);
  }

  private AuthorizationResult snapshot(UserAccount user, boolean includeInactive) {
    Graph graph = permissions.load();
    Set<Long> direct = new TreeSet<>();
    assignments.findByUserIdIn(List.of(user.getId())).forEach(link -> direct.add(link.getRoleId()));
    integrity.verifyUser(user, direct);
    boolean active = ACTIVE.equals(user.getStatus());
    Set<Long> configured = permissions.ancestors(graph, direct);
    Set<Long> enabled = active ? permissions.enabledAncestors(graph, direct) : Set.of();
    Set<Long> inherited = ancestorsOfParents(graph, direct, false);
    Set<Long> activeInherited = active ? ancestorsOfParents(graph, direct, true) : Set.of();
    List<AssignedRole> rows = (includeInactive ? configured : enabled).stream()
        .map(id -> new AssignedRole(id, graph.roles().get(id).getName(), direct.contains(id),
            inherited.contains(id), activeInherited.contains(id), enabled.contains(id)))
        .toList();
    return new AuthorizationResult(rows, applications(graph, direct, configured, enabled, active, includeInactive));
  }

  private Set<Long> ancestorsOfParents(Graph graph, Set<Long> direct, boolean enabledOnly) {
    Set<Long> result = new HashSet<>();
    for (Long id : direct) {
      if (enabledOnly && !ACTIVE.equals(graph.roles().get(id).getStatus())) {
        continue;
      }
      Set<Long> parents = graph.parents().getOrDefault(id, Set.of());
      result.addAll(enabledOnly ? permissions.enabledAncestors(graph, parents)
          : permissions.ancestors(graph, parents));
    }
    return result;
  }

  /** 有效条目仅返回有效来源，未生效条目保留配置来源。 */
  private List<Application> applications(Graph graph, Set<Long> direct, Set<Long> configured,
      Set<Long> enabled, boolean accountActive, boolean includeInactive) {
    Map<Long, List<Grant>> entries = new TreeMap<>();
    Map<Long, Set<Long>> configuredSources = sources(graph, configured);
    Map<Long, Set<Long>> enabledSources = sources(graph, enabled);
    for (Permission permission : graph.permissions().values().stream()
        .sorted(Comparator.comparing(Permission::getId)).toList()) {
      long id = permission.getId();
      BusinessApplication application = graph.applications().get(permission.getApplicationId());
      boolean accountDefault = accountActive && PERMISSION_CENTER.equals(application.getCode())
          && Set.of("permission:viewOwn", "request:submit", "request:withdraw").contains(permission.getCode());
      Set<Long> saved = configuredSources.getOrDefault(id, Set.of());
      Set<Long> activeSources = enabledSources.getOrDefault(id, Set.of());
      boolean active = permissions.available(graph, id) && (accountDefault || !activeSources.isEmpty());
      if (!active && (!includeInactive || saved.isEmpty())) {
        continue;
      }
      Set<Long> visible = active ? activeSources : saved;
      List<Endpoint> endpoints = Permission.LOGIN.equals(permission.getType())
          ? List.of(Endpoint.login())
          : apis.forPermission(id).stream().map(api -> new Endpoint("BUSINESS", api.operationId(),
              api.httpMethod(), api.path(), api.id())).toList();
      Grant row = new Grant(id, permission.getName(), permission.getCode(), permission.getType(),
          permission.getParentId(), active, permissions.references(graph, visible.stream().filter(direct::contains).toList()),
          permissions.references(graph, visible.stream().filter(role -> !direct.contains(role)).toList()),
          accountDefault, endpoints);
      entries.computeIfAbsent(application.getId(), key -> new ArrayList<>()).add(row);
    }
    return entries.entrySet().stream().map(entry -> {
      BusinessApplication application = graph.applications().get(entry.getKey());
      return new Application(application.getId(), application.getCode(), application.getName(), entry.getValue());
    }).toList();
  }

  private Map<Long, Set<Long>> sources(Graph graph, Set<Long> roles) {
    Map<Long, Set<Long>> sources = new TreeMap<>();
    for (Long role : roles) {
      for (Long permission : graph.direct().getOrDefault(role, Set.of())) {
        sources.computeIfAbsent(permission, id -> new TreeSet<>()).add(role);
      }
    }
    return sources;
  }

  private UserAccount requireUser(long id) {
    return users.findById(id).filter(user -> user.getDeletedAt() == null)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "用户不存在。"));
  }
}
