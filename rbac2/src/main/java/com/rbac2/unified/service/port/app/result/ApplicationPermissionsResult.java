package com.rbac2.unified.service.port.app.result;

import com.rbac2.unified.service.port.permission.result.MenuNodeResult;
import com.rbac2.unified.service.port.permission.result.PermissionResult;
import java.util.List;

/**
 * 一个应用的菜单—按钮权限树。
 *
 * @param applicationId 应用 ID
 * @param applicationName 应用名称
 * @param menus 菜单及其按钮
 */
public record ApplicationPermissionsResult(
    long applicationId, String applicationName, List<MenuNodeResult> menus,
    String status, PermissionResult loginPermission) {
  public ApplicationPermissionsResult(long applicationId, String applicationName, List<MenuNodeResult> menus) {
    this(applicationId, applicationName, menus, "ACTIVE", null);
  }
}
