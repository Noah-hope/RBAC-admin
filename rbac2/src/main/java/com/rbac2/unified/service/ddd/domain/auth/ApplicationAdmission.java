package com.rbac2.unified.service.ddd.domain.auth;

import com.rbac2.unified.service.ddd.domain.app.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.permission.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.permission.PermissionDefinition;
import com.rbac2.unified.service.ddd.domain.shared.DomainException;
import java.util.Collection;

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
      throw new DomainException(DomainException.Reason.APPLICATION_DISABLED, "该应用已停用。");
    }
    if (!hasLoginPermission(app, catalog, permissions)) {
      throw new DomainException(DomainException.Reason.APPLICATION_LOGIN_FORBIDDEN, "当前账号没有该应用的登录权。");
    }
  }

  private static boolean hasLoginPermission(BusinessApplication app, PermissionCatalog catalog,
      Collection<Long> permissions) {
    return catalog.codesIn(app.getId(), permissions).contains(PermissionDefinition.LOGIN_CODE);
  }
}
