package com.rbac2.unified.service.ddd.domain.model;

import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;

/** 目标应用的登录权由应用状态和用户的有效权限共同决定。 */
public final class ApplicationAdmission {
  private ApplicationAdmission() {}

  /** 单项权限检查用布尔值表示应用停用或当前用户缺少登录权。 */
  public static boolean allows(BusinessApplication app, PermissionCatalog catalog, Collection<Long> permissions) {
    return app.isActive() && hasLoginPermission(app, catalog, permissions);
  }

  /** 会话签发和身份读取返回具体的拒绝原因。 */
  public static void require(BusinessApplication app, PermissionCatalog catalog, Collection<Long> permissions) {
    if (!app.isActive()) {
      throw new ManagementFailure(ManagementFailure.Reason.APPLICATION_DISABLED, "该应用已停用。");
    }
    if (!hasLoginPermission(app, catalog, permissions)) {
      throw new ManagementFailure(ManagementFailure.Reason.APPLICATION_LOGIN_FORBIDDEN, "当前账号没有该应用的登录权。");
    }
  }

  /** 登录权限必须属于目标应用。 */
  private static boolean hasLoginPermission(BusinessApplication app, PermissionCatalog catalog,
      Collection<Long> permissions) {
    return catalog.codesIn(app.getId(), permissions).contains(PermissionDefinition.LOGIN_CODE);
  }

  /** 每个应用编码只能出现一次，并且都必须已登记。 */
  public static void requireSelection(List<String> codes, List<BusinessApplication> selected) {
    if (selected.size() != codes.size() || new HashSet<>(codes).size() != codes.size()) {
      throw new ManagementFailure(ManagementFailure.Reason.INVALID_REQUEST, "请选择已登记的应用。");
    }
  }

  /**
   * 当前会话及目标应用所需的授权数据。
   *
   * @param user 已认证的用户
   * @param app 目标应用
   * @param hierarchy 角色及继承关系
   * @param catalog 应用权限目录
   * @param revision 授权缓存对应的数据版本
   */
  public record Snapshot(User user, BusinessApplication app, RoleHierarchy hierarchy,
                         PermissionCatalog catalog, long revision) {}
}
