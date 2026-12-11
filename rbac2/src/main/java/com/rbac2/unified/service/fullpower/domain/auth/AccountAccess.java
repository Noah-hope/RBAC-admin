package com.rbac2.unified.service.fullpower.domain.auth;

import com.rbac2.unified.service.fullpower.domain.auth.AccessDirectory.App;
import com.rbac2.unified.service.fullpower.domain.auth.AccessDirectory.Route;
import com.rbac2.unified.service.fullpower.domain.role.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.Permission;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

/** 一次授权快照，统一判断应用准入、API 和有效权限来源。 */
public final class AccountAccess {
  private final AccessDirectory directory;
  private final Set<Long> direct;
  private final ApplicationPrivileges privileges;

  /** 由账户与当前角色关系建立受保护的授权快照。 */
  public AccountAccess(long user, AccessDirectory directory, RoleHierarchy graph) {
    this.directory = directory;
    this.direct = directory.activeRoles(user);
    this.privileges = new ApplicationPrivileges(graph, direct);
  }

  /** 应用登记与权限目录维护仅限总管理员。 */
  public static void requireTotalAdministrator(SessionUser actor) {
    if (!"TOTAL_ADMIN".equals(actor.managementRole())) {
      throw new ManagementFailure(FORBIDDEN, "当前操作仅限总管理员。");
    }
  }

  public App application(String code) {
    return directory.application(code).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "应用不存在。"));
  }

  public Route operation(App app, String code) {
    return directory.operation(app.id(), code).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "API未登记。"));
  }

  public boolean loginAllowed(App app) {
    return privileges.loginAllowed(app);
  }

  public void requireLogin(App app) {
    privileges.requireLogin(app);
  }

  public List<Permission> permissions(App app) {
    return privileges.permissions(app);
  }

  public List<String> roleCodes(App app) {
    if (app.mappedRoles()) {
      List<Long> business = privileges.effectiveBusinessRoles().stream().sorted().toList();
      return business.isEmpty() ? List.of() : directory.roleCodes(app.id(), business);
    }
    return privileges.contributingRoleIds(app);
  }

  public boolean allows(App app, Route endpoint) {
    return privileges.allows(app, endpoint);
  }

  /** 管理路由和外部目录均要求登记，目录错误保留应用登录错误及接口拒绝的区别。 */
  public void requireManagementApi(String method, String path) {
    App app = application(ApplicationPrivileges.CENTER);
    Route route = directory.route(app.id(), method, path)
        .orElseThrow(() -> new ManagementFailure(FORBIDDEN, "管理API未登记。"));
    if (!loginAllowed(app) || !allows(app, route)) {
      throw forbidden();
    }
  }

  public void requireDirectoryApi(String code, String operation) {
    App app = application(code);
    requireLogin(app);
    if (directory.operation(app.id(), operation).filter(route -> allows(app, route)).isEmpty()) {
      throw forbidden();
    }
  }

  public Set<Long> direct() {
    return direct;
  }

  public Set<Long> sources(long permission) {
    return privileges.grants().get(permission);
  }

  public Map<Long, Set<Long>> grants() {
    return privileges.grants();
  }

  private ManagementFailure forbidden() {
    return new ManagementFailure(FORBIDDEN, "没有该接口的调用权限。");
  }
}
