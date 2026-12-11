package com.rbac2.unified.service.fullpower.application.auth;

import com.rbac2.unified.service.fullpower.application.role.RoleViews;
import com.rbac2.unified.service.fullpower.domain.auth.AccessDirectory;
import com.rbac2.unified.service.fullpower.domain.auth.AccessDirectory.App;
import com.rbac2.unified.service.fullpower.domain.auth.AccessDirectory.Route;
import com.rbac2.unified.service.fullpower.domain.auth.AccessDirectory.Routes;
import com.rbac2.unified.service.fullpower.domain.auth.AccountAccess;
import com.rbac2.unified.service.fullpower.domain.role.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.Permission;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.gateway.AuthorizationCache;
import com.rbac2.unified.service.port.auth.query.ApplicationAccessQuery;
import com.rbac2.unified.service.port.auth.result.ApplicationAccessResult;
import com.rbac2.unified.service.port.auth.result.ApplicationAccessResult.ApiOption;
import com.rbac2.unified.service.port.auth.result.CurrentUserResult;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.AssignedRole;
import com.rbac2.unified.service.port.permission.result.MyApplicationPermissionsResult;
import com.rbac2.unified.service.port.permission.result.MyMenuResult;
import com.rbac2.unified.service.port.permission.result.MyPermissionRefResult;
import com.rbac2.unified.service.port.permission.result.MyPermissionsResult;
import com.rbac2.unified.service.port.role.result.RoleRefResult;
import com.rbac2.unified.service.port.shared.result.ApiCheckResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.shared.result.PermissionCheckResult;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 将领域授权快照映射到共享权限检查和本人权限视图。 */
@Service
@Primary
@Profile("fullpower")
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class FullPowerPermissionCheckService implements PermissionCheckUseCase {
  private final AccessCatalogService catalog;
  private final AccessDirectory directory;
  private final RoleRepository roles;
  private final AuthorizationCache cache;

  /** 缓存目标应用当前有效的权限编码。 */
  public record Codes(List<String> values) {}

  @Override
  public CurrentUserResult current(SessionUser actor, String code) {
    AccountAccess access = catalog.access(actor.id());
    App app = access.application(code);
    access.requireLogin(app);
    Codes permissions = cache.read("fullpower:current", Codes.class,
        () -> new Codes(access.permissions(app).stream().map(Permission::code).distinct().toList()),
        actor.id(), app.id());
    return new CurrentUserResult(Long.toString(actor.id()), access.roleCodes(app), permissions.values(),
        actor.name(), actor.username(), actor.id(), actor.departmentId(), actor.managementRole());
  }

  @Override
  public PermissionCheckResult checkPermission(long user, String code, String permission) {
    AccountAccess access = catalog.access(user);
    App app = access.application(code);
    if (!access.loginAllowed(app)) {
      return new PermissionCheckResult(false);
    }
    return cache.read("fullpower:permission", PermissionCheckResult.class, () -> new PermissionCheckResult(
        access.permissions(app).stream().anyMatch(item -> item.code().equals(permission))), user, app.id(), permission);
  }

  @Override
  public ApiCheckResult checkApi(long user, String code, String operation) {
    AccountAccess access = catalog.access(user);
    App app = access.application(code);
    Route route = access.operation(app, operation);
    if (!access.loginAllowed(app)) {
      return new ApiCheckResult(operation, false);
    }
    return cache.read("fullpower:api", ApiCheckResult.class,
        () -> new ApiCheckResult(operation, access.allows(app, route)), user, app.id(), route.id());
  }

  @Override
  public void requireManagementApi(long user, String method, String path) {
    catalog.access(user).requireManagementApi(method, path);
  }

  @Override
  public ApplicationAccessResult applicationAccess(long user, ApplicationAccessQuery query) {
    AccountAccess access = catalog.access(user);
    App app = access.application(query.applicationCode());
    boolean login = access.loginAllowed(app);
    if (query.operationId() != null) {
      Route route = access.operation(app, query.operationId());
      return new ApplicationAccessResult(app.code(), login, null, route.operation(), login && access.allows(app, route));
    }
    Routes routes = directory.routes(app.id(), query.page(), query.pageSize());
    return new ApplicationAccessResult(app.code(), login, new PageResult<>(routes.items().stream()
        .map(route -> new ApiOption(route.operation(), route.method())).toList(),
        query.page(), query.pageSize(), routes.total()), null, null);
  }

  @Override
  public MyPermissionsResult mine(long user) {
    RoleHierarchy graph = new RoleHierarchy(roles.snapshot());
    AccountAccess access = catalog.access(user, graph);
    Set<Long> direct = access.direct();
    List<RoleRefResult> business = references(graph, direct.stream()
        .filter(id -> RoleHierarchy.BUSINESS.equals(graph.require(id).type()))
        .filter(id -> RoleHierarchy.ACTIVE.equals(graph.require(id).status())).toList());
    Set<Long> inherited = graph.inherited(direct, false);
    Set<Long> effectiveInherited = graph.inherited(direct, true);
    List<AssignedRole> assigned = graph.ancestors(direct, true).stream().map(id -> new AssignedRole(id,
        graph.require(id).name(), direct.contains(id), inherited.contains(id), effectiveInherited.contains(id), true)).toList();
    AuthorizationResult authorization = new AuthorizationResult(assigned, new RoleViews(roles, graph)
        .authorizedApplications(direct, access.grants(), access.grants(), true));
    List<MyApplicationPermissionsResult> apps = directory.applications().stream().map(app -> {
      List<Permission> permissions = access.permissions(app);
      List<MyMenuResult> menus = permissions.stream().filter(permission -> "MENU".equals(permission.type()))
          .map(menu -> new MyMenuResult(menu.id(), menu.name(), menu.code(), references(graph, access.sources(menu.id())),
              permissions.stream().filter(button -> Long.valueOf(menu.id()).equals(button.parentId()))
                  .map(button -> new MyPermissionRefResult(button.id(), button.name(), button.code(),
                      references(graph, access.sources(button.id())))).toList())).toList();
      return new MyApplicationPermissionsResult(app.id(), app.name(), app.code(), menus);
    }).toList();
    return new MyPermissionsResult(business, apps, authorization);
  }

  private List<RoleRefResult> references(RoleHierarchy graph, Collection<Long> ids) {
    return ids.stream().sorted().map(id -> new RoleRefResult(id, graph.require(id).name())).toList();
  }
}
