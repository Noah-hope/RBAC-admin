package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.APPLICATION_DISABLED;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.APPLICATION_LOGIN_FORBIDDEN;

import com.rbac2.unified.service.fullpower.domain.model.AccountAccess.App;
import com.rbac2.unified.service.fullpower.domain.model.AccountAccess.Route;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 一个账号在授权快照中的应用登录权、权限和角色标签。 */
public final class ApplicationPrivileges {
  public static final String CENTER = "permission-center";
  private static final String LOGIN = "application:login";
  private final RoleHierarchy hierarchy;
  private final Set<Long> direct;
  private final Map<Long, Set<Long>> grants;

  /** 从直接角色计算有效权限及其来源。 */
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

  /** 拒绝停用应用和未获登录许可的账号。 */
  public void requireLogin(App app) {
    if (!app.enabled()) {
      throw new ManagementFailure(APPLICATION_DISABLED, "目标应用已停用。");
    }
    if (!loginAllowed(app)) {
      throw new ManagementFailure(APPLICATION_LOGIN_FORBIDDEN, "当前账号没有该应用的登录权。");
    }
  }

  /** 列出指定应用内生效的权限。 */
  public List<Permission> permissions(App app) {
    return grants.keySet().stream().map(hierarchy::permission)
        .filter(permission -> permission.applicationId() == app.id()).toList();
  }

  /** 按管理接口策略判断是否允许访问。 */
  public boolean allows(App app, Route route) {
    return new ManagementApi(route.id(), app.code(), route.operation(), route.permissions())
        .allows(grants.keySet());
  }

  /** 未配置应用角色映射时，返回提供本应用有效权限的直接角色。 */
  public List<String> contributingRoleIds(App app) {
    return direct.stream().sorted().filter(id -> hierarchy.sources(List.of(id), true).keySet().stream()
        .map(hierarchy::permission).anyMatch(permission -> permission.applicationId() == app.id()))
        .map(String::valueOf).toList();
  }

  /** 筛出有效的业务角色及继承来源。 */
  public Set<Long> effectiveBusinessRoles() {
    return hierarchy.ancestors(direct, true).stream()
        .filter(id -> hierarchy.require(id).type() == RoleType.BUSINESS).collect(Collectors.toSet());
  }

  /** 以启用的直接角色确定管理身份。 */
  public String managementRole() {
    Set<String> types = direct.stream().map(hierarchy::require)
        .filter(role -> role.status() == ResourceStatus.ACTIVE).map(role -> role.type().name()).collect(Collectors.toSet());
    if (types.contains("TOTAL_ADMIN")) {
      return "TOTAL_ADMIN";
    }
    return types.contains("DEPARTMENT_ADMIN") ? "DEPARTMENT_ADMIN" : "NONE";
  }

  /** 当前快照的有效授权来源。 */
  public Map<Long, Set<Long>> grants() {
    return grants;
  }

  /** 基于本次角色图计算直接角色对应的授权。 */
  public static ApplicationPrivileges from(RoleHierarchy graph, Set<Long> direct) {
    return new ApplicationPrivileges(graph, direct);
  }
}
