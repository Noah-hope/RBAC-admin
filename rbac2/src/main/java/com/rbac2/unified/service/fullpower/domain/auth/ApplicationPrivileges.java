package com.rbac2.unified.service.fullpower.domain.auth;

import com.rbac2.unified.service.fullpower.domain.auth.AccessDirectory.App;
import com.rbac2.unified.service.fullpower.domain.auth.AccessDirectory.Route;
import com.rbac2.unified.service.fullpower.domain.role.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.Permission;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.APPLICATION_DISABLED;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.APPLICATION_LOGIN_FORBIDDEN;

/** 一个账号在授权快照中的应用登录权、权限和角色标签。 */
public final class ApplicationPrivileges {
  public static final String CENTER = "permission-center";
  private static final String LOGIN = "application:login";
  private static final Set<String> SELF_SERVICE = Set.of("getMyPermissions", "getMyApplicationAccess",
      "getRequestablePermissions", "listPermissionRequests", "createPermissionRequest",
      "getPermissionRequest", "withdrawPermissionRequest");

  private final RoleHierarchy hierarchy;
  private final Set<Long> direct;
  private final Map<Long, Set<Long>> grants;

  public ApplicationPrivileges(RoleHierarchy hierarchy, Set<Long> direct) {
    this.hierarchy = hierarchy;
    this.direct = direct;
    this.grants = hierarchy.sources(direct, true);
  }

  /** 只有启用应用及有效登录许可同时存在时允许准入。 */
  public boolean loginAllowed(App app) {
    return app.enabled() && hasPermission(app, LOGIN);
  }

  /** 仅匹配目标应用内已生效的权限编码。 */
  public boolean hasPermission(App app, String code) {
    return permissions(app).stream().anyMatch(permission -> permission.code().equals(code));
  }

  public void requireLogin(App app) {
    if (!app.enabled()) {
      throw new ManagementFailure(APPLICATION_DISABLED, "目标应用已停用。");
    }
    if (!loginAllowed(app)) {
      throw new ManagementFailure(APPLICATION_LOGIN_FORBIDDEN, "当前账号没有该应用的登录权。");
    }
  }

  public List<Permission> permissions(App app) {
    return grants.keySet().stream().map(hierarchy::permission)
        .filter(permission -> permission.applicationId() == app.id()).toList();
  }

  public boolean allows(App app, Route route) {
    return CENTER.equals(app.code()) && SELF_SERVICE.contains(route.operation())
        || route.permissions().stream().anyMatch(grants::containsKey);
  }

  /** 未配置应用角色映射时，返回提供本应用有效权限的直接角色。 */
  public List<String> contributingRoleIds(App app) {
    return direct.stream().sorted().filter(id -> hierarchy.sources(List.of(id), true).keySet().stream()
        .map(hierarchy::permission).anyMatch(permission -> permission.applicationId() == app.id()))
        .map(String::valueOf).toList();
  }

  public Set<Long> effectiveBusinessRoles() {
    return hierarchy.ancestors(direct, true).stream()
        .filter(id -> RoleHierarchy.BUSINESS.equals(hierarchy.require(id).type())).collect(Collectors.toSet());
  }

  public String managementRole() {
    Set<String> types = direct.stream().map(hierarchy::require)
        .filter(role -> RoleHierarchy.ACTIVE.equals(role.status())).map(role -> role.type()).collect(Collectors.toSet());
    if (types.contains("TOTAL_ADMIN")) {
      return "TOTAL_ADMIN";
    }
    return types.contains("DEPARTMENT_ADMIN") ? "DEPARTMENT_ADMIN" : "NONE";
  }

  public Map<Long, Set<Long>> grants() {
    return grants;
  }
}
