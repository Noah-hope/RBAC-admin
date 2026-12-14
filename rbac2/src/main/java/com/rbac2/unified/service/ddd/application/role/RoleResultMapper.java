package com.rbac2.unified.service.ddd.application.role;

import com.rbac2.unified.service.ddd.domain.model.Api;
import com.rbac2.unified.service.ddd.domain.model.EffectivePermission;
import com.rbac2.unified.service.ddd.domain.model.Permission;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.model.PermissionDefinition;
import com.rbac2.unified.service.ddd.domain.model.PermissionType;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.Application;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.AssignedRole;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.Endpoint;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.Grant;
import com.rbac2.unified.service.port.role.result.EffectivePermissionResult;
import com.rbac2.unified.service.port.role.result.RoleApplicationSummaryResult;
import com.rbac2.unified.service.port.role.result.RoleDetailsResult;
import com.rbac2.unified.service.port.role.result.RoleSummaryResult;
import com.rbac2.unified.service.port.shared.result.RoleRefResult;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * 把领域对象组装成角色用例的返回结果。组装只做格式转换，不包含业务规则。
 *
 * <p>权限申请的候选角色和角色创建申请的有效权限预览也使用同样的格式，因此对其他应用服务公开。
 */
@Component
@Profile("ddd")
public class RoleResultMapper {

  /** 组装角色列表行，有效权限数包含继承得到的权限。 */
  RoleSummaryResult summary(
      Role role, RoleHierarchy hierarchy, PermissionCatalog catalog, Map<Long, String> applicationNames) {
    Set<Long> effective = catalog.activeIds(hierarchy.effectivePermissionIds(role.getId()));
    return new RoleSummaryResult(
        role.getId(),
        role.getName(),
        role.getDescription(),
        applicationSummaries(effective, catalog, applicationNames),
        role.getType().name(),
        refs(hierarchy, hierarchy.parentsOf(role.getId())),
        refs(hierarchy, hierarchy.childrenOf(role.getId())),
        role.getDirectPermissionIds().size(),
        effective.size(), role.getStatus().name());
  }

  /**
   * 组装角色详情，有效权限逐条标明获得方式和来源角色；直接权限 ID 按升序返回。
   *
   * @param role 角色聚合
   * @param hierarchy 当前角色继承图
   * @param catalog 权限目录
   * @param assignedUserCount 持有该角色的用户数
   * @param applicationNames 按应用 ID 索引的应用名称
   * @return 角色详情
   */
  public RoleDetailsResult details(
      Role role, RoleHierarchy hierarchy, PermissionCatalog catalog, long assignedUserCount,
      Map<Long, String> applicationNames) {
    List<EffectivePermissionResult> effective =
        effectivePermissions(hierarchy.effectivePermissionsOf(role.getId()).stream()
            .filter(permission -> catalog.activeIds(List.of(permission.permissionId())).contains(permission.permissionId()))
            .toList(), hierarchy, catalog);
    Set<Long> effectiveIds =
        effective.stream().map(EffectivePermissionResult::id).collect(Collectors.toSet());
    List<Long> direct = role.getDirectPermissionIds().stream().sorted().toList();
    return new RoleDetailsResult(
        role.getId(),
        role.getName(),
        role.getDescription(),
        applicationSummaries(effectiveIds, catalog, applicationNames),
        role.getType().name(),
        refs(hierarchy, hierarchy.parentsOf(role.getId())),
        refs(hierarchy, hierarchy.childrenOf(role.getId())),
        direct.size(),
        effective.size(),
        direct,
        effective,
        assignedUserCount, role.getStatus().name(), List.of());
  }

  /**
   * 把有效权限转换为结果，补上权限资料和来源角色名称。
   *
   * @param effective 领域层计算出的有效权限
   * @param hierarchy 当前角色继承图，提供来源角色名称
   * @param catalog 权限目录
   * @return 顺序不变的有效权限结果
   */
  public static List<EffectivePermissionResult> effectivePermissions(
      List<EffectivePermission> effective, RoleHierarchy hierarchy, PermissionCatalog catalog) {
    return effective.stream()
        .map(
            e -> {
              Permission p = catalog.get(e.permissionId());
              return new EffectivePermissionResult(
                  p.id(),
                  p.applicationId(),
                  p.name(),
                  p.code(),
                  p.type().name(),
                  p.parentId(),
                  e.acquisition().name(),
                  refs(hierarchy, e.sourceRoleIds()));
            })
        .toList();
  }

  /** 按应用统计权限数量，结果按应用 ID 升序排列。 */
  private List<RoleApplicationSummaryResult> applicationSummaries(
      Set<Long> permissionIds, PermissionCatalog catalog, Map<Long, String> applicationNames) {
    Map<Long, Long> counts = new TreeMap<>();
    permissionIds.forEach(id -> counts.merge(catalog.get(id).applicationId(), 1L, Long::sum));
    return counts.entrySet().stream()
        .map(e -> new RoleApplicationSummaryResult(e.getKey(), applicationNames.get(e.getKey()), e.getValue()))
        .toList();
  }

  /** 把角色 ID 转换为按 ID 升序排列的角色引用。 */
  public static List<RoleRefResult> refs(RoleHierarchy hierarchy, Collection<Long> ids) {
    return ids.stream().sorted().map(id -> new RoleRefResult(id, hierarchy.nameOf(id))).toList();
  }

  /** 将领域授权详情转换为共享查询结果，保留领域计算顺序。 */
  public AuthorizationResult toAuthorizationResult(
      RoleHierarchy hierarchy, RoleHierarchy.Authorization authorization,
      Map<Long, List<PermissionDefinition>> definitionsByApp, Map<Long, List<Api>> apisByApp) {
    List<AssignedRole> assignments = authorization.roles().stream()
        .map(role -> new AssignedRole(role.roleId(), role.roleName(), role.direct(), role.inherited(),
            role.effectiveInherited(), role.effective())).toList();
    List<Application> apps = authorization.applications().stream()
        .map(group -> application(hierarchy, group,
            definitionsByApp.get(group.application().getId()), apisByApp.get(group.application().getId()))).toList();
    return new AuthorizationResult(assignments, apps);
  }

  /** 按应用组装接口绑定，登录权限绑定统一登录入口。 */
  private Application application(
      RoleHierarchy hierarchy, RoleHierarchy.ApplicationGrants group,
      List<PermissionDefinition> permissions, List<Api> apis) {
    long appId = group.application().getId();
    Map<Long, PermissionDefinition> definitions = permissions.stream()
        .collect(Collectors.toMap(PermissionDefinition::getId, Function.identity()));
    Map<Long, Api> endpoints = apis.stream()
        .collect(Collectors.toMap(Api::getId, Function.identity()));
    List<Grant> grants = group.grants().stream().map(grant -> {
      Permission permission = grant.permission();
      List<Endpoint> bindings = permission.type() == PermissionType.LOGIN
          ? List.of(Endpoint.login())
          : definitions.get(permission.id()).getApiIds().stream().map(endpoints::get)
              .map(api -> new Endpoint("BUSINESS", api.getOperationId(), api.getHttpMethod(), api.getPath(), api.getId()))
              .toList();
      return new Grant(permission.id(), permission.name(), permission.code(), permission.type().name(),
          permission.parentId(), grant.effective(), roleRefs(hierarchy, grant.directSourceRoleIds()),
          roleRefs(hierarchy, grant.inheritedSourceRoleIds()), grant.accountDefault(), bindings);
    }).toList();
    return new Application(appId, group.application().getCode(), group.application().getName(), grants);
  }

  /** 按领域返回的来源顺序补齐角色名称。 */
  private List<RoleRefResult> roleRefs(RoleHierarchy hierarchy, List<Long> ids) {
    return ids.stream().map(id -> new RoleRefResult(id, hierarchy.nameOf(id))).toList();
  }
}
