package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.fullpower.domain.collaboration.AccountAccessDependencies;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.PermissionCodes;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 一次授权快照，统一判断应用准入、API 和有效权限来源。 */
public final class AccountAccess {
  private final long user;
  private final AccountAccessDependencies dependencies;
  private final RoleHierarchy graph;
  private final Set<Long> direct;
  private final ApplicationPrivileges privileges;

  /** 账户与权限来源共享本次加载的角色图。 */
  private AccountAccess(long user, AccountAccessDependencies dependencies, RoleHierarchy graph, Set<Long> direct) {
    this.user = user;
    this.dependencies = dependencies;
    this.graph = graph;
    this.direct = direct;
    this.privileges = ApplicationPrivileges.from(graph, direct);
  }

  private App application(String code) {
    return dependencies.directory().application(code).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "应用不存在。"));
  }

  private Route operation(App app, String code) {
    return dependencies.directory().operation(app.id(), code).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "API未登记。"));
  }

  private List<String> roleCodes(App app) {
    if (app.mappedRoles()) {
      List<Long> business = privileges.effectiveBusinessRoles().stream().sorted().toList();
      return business.isEmpty() ? List.of() : dependencies.directory().roleCodes(app.id(), business);
    }
    return privileges.contributingRoleIds(app);
  }

  /** 管理路由和外部目录均要求登记，目录错误保留应用登录错误及接口拒绝的区别。 */
  public void requireManagementApi(String method, String path) {
    App app = application(ApplicationPrivileges.CENTER);
    Route route = dependencies.directory().route(app.id(), method, path)
        .orElseThrow(() -> new ManagementFailure(FORBIDDEN, "管理API未登记。"));
    if (!privileges.loginAllowed(app) || !privileges.allows(app, route)) {
      throw forbidden();
    }
  }

  /** 校验身份目录接口的准入和授权。 */
  public void requireDirectoryApi(String code, String operation) {
    App app = application(code);
    privileges.requireLogin(app);
    if (dependencies.directory().operation(app.id(), operation).filter(route -> privileges.allows(app, route)).isEmpty()) {
      throw forbidden();
    }
  }

  /** 账号在目标应用中的角色和权限码。 */
  public record Current(List<String> roles, List<String> permissions) {}

  /** 应用准入与指定接口检查结果。 */
  public record Preview(String code, boolean login, Routes routes, String operation, Boolean allowed) {}

  /** 本人可见的菜单和按钮。 */
  public record Menu(Permission permission, List<Permission> buttons) {}

  /** 按应用归组的菜单。 */
  public record ApplicationMenus(App app, List<Menu> menus) {}

  /** 本人授权及其有效来源。 */
  public record Personal(List<Long> businessRoles, List<ApplicationMenus> applications,
                         RoleHierarchy.Authorization authorization, Map<Long, Set<Long>> grants) {
    /** 列出指定权限的来源角色。 */
    public Set<Long> sources(long permission) {
      return grants.get(permission);
    }
  }

  /** 校验应用准入并返回账号权限。 */
  public Current current(String code) {
    App app = application(code);
    privileges.requireLogin(app);
    PermissionCodes permissions = dependencies.cache().read("fullpower:current", PermissionCodes.class,
        () -> new PermissionCodes(privileges.permissions(app).stream().map(Permission::code).distinct().toList()), user, app.id());
    return new Current(roleCodes(app), permissions.values());
  }

  /** 检查已登录账号是否持有目标权限。 */
  public boolean checkPermission(String code, String permission) {
    App app = application(code);
    return privileges.loginAllowed(app) && dependencies.cache().read("fullpower:permission:allowed", Boolean.class,
        () -> privileges.hasPermission(app, permission), user, app.id(), permission);
  }

  /** 校验应用准入和接口绑定的权限。 */
  public boolean checkApi(String code, String operation) {
    App app = application(code);
    Route route = operation(app, operation);
    return privileges.loginAllowed(app) && dependencies.cache().read("fullpower:api:allowed", Boolean.class,
        () -> privileges.allows(app, route), user, app.id(), route.id());
  }

  /** 指定接口时判断可用性，否则只分页列出登记的接口。 */
  public Preview preview(String code, String operation, int page, int size) {
    App app = application(code);
    boolean login = privileges.loginAllowed(app);
    if (operation == null) {
      return new Preview(app.code(), login, dependencies.directory().routes(app.id(), page, size), null, null);
    }
    Route route = operation(app, operation);
    return new Preview(app.code(), login, null, route.operation(), login && privileges.allows(app, route));
  }

  /** 汇总本人有效角色和可见菜单。 */
  public Personal mine() {
    List<Long> business = direct.stream().filter(id -> graph.require(id).type() == RoleType.BUSINESS)
        .filter(id -> graph.require(id).status() == ResourceStatus.ACTIVE).toList();
    RoleHierarchy.Authorization authorization = graph.personal(dependencies.roles(), direct, privileges.grants());
    return new Personal(business, dependencies.directory().applications().stream().map(this::menus).toList(), authorization,
        privileges.grants());
  }

  private ApplicationMenus menus(App app) {
    List<Permission> permissions = privileges.permissions(app);
    List<Menu> menus = permissions.stream().filter(permission -> "MENU".equals(permission.type()))
        .map(menu -> new Menu(menu, permissions.stream()
            .filter(button -> Long.valueOf(menu.id()).equals(button.parentId())).toList())).toList();
    return new ApplicationMenus(app, menus);
  }

  private ManagementFailure forbidden() {
    return new ManagementFailure(FORBIDDEN, "没有该接口的调用权限。");
  }

  /** 应用的启用状态和角色码模式。 */
  public record App(long id, String name, String code, boolean enabled, boolean mappedRoles) {}

  /** API 登记及能访问该接口的权限。 */
  public record Route(long id, String operation, String method, Set<Long> permissions) {}

  /** 一个应用的 API 查询页。 */
  public record Routes(List<Route> items, long total) {}

  /** 身份目录与鉴权入口共用同一次加载的直接角色和权限图。 */
  public static AccountAccess create(long user, AccountAccessDependencies dependencies) {
    return new AccountAccess(user, dependencies, RoleHierarchy.from(dependencies.roles().snapshot()),
        dependencies.directory().activeRoles(user));
  }
}
