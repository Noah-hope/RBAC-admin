package com.rbac2.unified.api.app.vo;

import com.rbac2.unified.api.permission.vo.MenuNodeVO;
import com.rbac2.unified.api.permission.vo.PermissionVO;
import java.util.List;

/**
 * 一个应用的菜单—按钮权限树。
 *
 * @param applicationId 应用 ID
 * @param applicationName 应用名称
 * @param menus 菜单及其按钮
 */
public record ApplicationPermissionsVO(
    long applicationId, String applicationName, List<MenuNodeVO> menus,
    String status, PermissionVO loginPermission) {
  public ApplicationPermissionsVO(long applicationId, String applicationName, List<MenuNodeVO> menus) {
    this(applicationId, applicationName, menus, "ACTIVE", null);
  }
}
