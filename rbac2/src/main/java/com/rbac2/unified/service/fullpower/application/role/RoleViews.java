package com.rbac2.unified.service.fullpower.application.role;

import com.rbac2.unified.service.fullpower.domain.role.RoleConfiguration.Draft;
import com.rbac2.unified.service.fullpower.domain.role.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.Permission;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.State;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.Application;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.Endpoint;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.Grant;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.port.role.result.EffectivePermissionResult;
import com.rbac2.unified.service.port.role.result.RoleApplicationSummaryResult;
import com.rbac2.unified.service.port.role.result.RoleDetailsResult;
import com.rbac2.unified.service.port.role.result.RoleSummaryResult;
import com.rbac2.unified.service.port.shared.result.RoleRefResult;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;

/** 从统一角色快照生成角色列表及详情。 */
@RequiredArgsConstructor
public final class RoleViews {
  private final RoleRepository repository;
  private final RoleHierarchy graph;

  /** 将共享命令转成直接配置与审批共用的角色草案。 */
  public static Draft draft(ConfigureRoleCommand input) {
    return new Draft(input.getName(), input.getDescription(), input.getPermissionIds(), input.getInheritedRoleIds());
  }

  /** 汇总角色有效权限和直接继承关系。 */
  RoleSummaryResult summary(State role) {
    Set<Long> effective = graph.sources(List.of(role.id()), true).keySet();
    return new RoleSummaryResult(role.id(), role.name(), role.description(), applications(effective), role.type(),
        references(role.parents()), references(graph.children(role.id())), role.permissions().size(), effective.size(),
        role.status());
  }

  /** 展示直接权限、有效权限来源和保留的配置记录。 */
  public RoleDetailsResult details(State role) {
    RoleSummaryResult summary = summary(role);
    Map<Long, Set<Long>> sources = graph.sources(List.of(role.id()), true);
    Map<Long, Set<Long>> inherited = graph.sources(role.parents(), true);
    List<EffectivePermissionResult> effective = sources.entrySet().stream().map(entry -> {
      Permission p = graph.permission(entry.getKey());
      String acquisition = !role.permissions().contains(p.id()) ? "INHERITED"
          : inherited.containsKey(p.id()) ? "BOTH" : "DIRECT";
      return new EffectivePermissionResult(p.id(), p.applicationId(), p.name(), p.code(), p.type(), p.parentId(),
          acquisition, references(entry.getValue()));
    }).toList();
    return new RoleDetailsResult(role.id(), role.name(), role.description(), summary.applications(), role.type(),
        summary.inheritedRoles(), summary.inheritedByRoles(), summary.directPermissionCount(),
        summary.effectivePermissionCount(), role.permissions().stream().sorted().toList(), effective,
        repository.assignedCount(role.id()), role.status(),
        authorizedApplications(Set.of(role.id()), graph.sources(List.of(role.id()), false), sources, false));
  }

  /** 按角色标识顺序生成引用。 */
  List<RoleRefResult> references(Collection<Long> ids) {
    return ids.stream().sorted().map(id -> new RoleRefResult(id, graph.require(id).name())).toList();
  }

  private List<RoleApplicationSummaryResult> applications(Set<Long> permissionIds) {
    Map<Long, List<Permission>> byApp = new TreeMap<>();
    permissionIds.stream().map(graph::permission)
        .forEach(permission -> byApp.computeIfAbsent(permission.applicationId(), ignored -> new ArrayList<>()).add(permission));
    return byApp.entrySet().stream().map(entry -> new RoleApplicationSummaryResult(entry.getKey(),
        entry.getValue().getFirst().applicationName(), entry.getValue().size())).toList();
  }

  /** 使用统一权限视图，账号缺省权限与角色来源分别记录。 */
  public List<Application> authorizedApplications(Set<Long> direct, Map<Long, Set<Long>> configured,
                                                   Map<Long, Set<Long>> active, boolean accountDefaults) {
    Set<Long> defaults = new TreeSet<>();
    if (accountDefaults) {
      graph.permissions().stream().filter(permission -> permission.available()
          && "permission-center".equals(permission.applicationCode())
          && Set.of("permission:viewOwn", "request:submit", "request:withdraw").contains(permission.code()))
          .map(Permission::id).forEach(defaults::add);
    }
    Set<Long> ids = new TreeSet<>(configured.keySet());
    ids.addAll(defaults);
    Map<Long, List<RoleRepository.Endpoint>> endpoints = repository.endpoints(ids);
    Map<Long, List<Grant>> grants = new TreeMap<>();
    Map<Long, Permission> applications = new TreeMap<>();
    ids.forEach(id -> {
      Permission permission = graph.permission(id);
      boolean accountDefault = defaults.contains(id);
      boolean enabled = active.containsKey(id) || accountDefault;
      Set<Long> visible = enabled ? active.getOrDefault(id, Set.of()) : configured.get(id);
      List<Endpoint> routes = "LOGIN".equals(permission.type()) ? List.of(Endpoint.login())
          : endpoints.getOrDefault(id, List.of()).stream()
              .map(route -> new Endpoint("BUSINESS", route.operationId(), route.method(), route.path(), route.id())).toList();
      Grant grant = new Grant(id, permission.name(), permission.code(), permission.type(), permission.parentId(),
          enabled, references(visible.stream().filter(direct::contains).toList()),
          references(visible.stream().filter(source -> !direct.contains(source)).toList()), accountDefault, routes);
      grants.computeIfAbsent(permission.applicationId(), ignored -> new ArrayList<>()).add(grant);
      applications.put(permission.applicationId(), permission);
    });
    return grants.entrySet().stream().map(entry -> {
      Permission app = applications.get(entry.getKey());
      return new Application(entry.getKey(), app.applicationCode(), app.applicationName(), entry.getValue());
    }).toList();
  }
}
