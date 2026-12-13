package com.rbac2.unified.service.port.permission.result;

import com.rbac2.unified.service.port.shared.result.RoleRefResult;
import java.util.List;

/**
 * 当前用户的业务角色和按应用分组的有效权限。
 *
 * @param businessRoles 直接分配的业务角色
 * @param applications 各应用的菜单—按钮权限
 */
public record MyPermissionsResult(
    List<RoleRefResult> businessRoles, List<MyApplicationPermissionsResult> applications, AuthorizationResult authorization) {
  public MyPermissionsResult(List<RoleRefResult> businessRoles, List<MyApplicationPermissionsResult> applications) {
    this(businessRoles, applications, null);
  }
}
