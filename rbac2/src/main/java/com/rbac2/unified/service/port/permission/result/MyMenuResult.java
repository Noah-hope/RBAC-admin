package com.rbac2.unified.service.port.permission.result;

import com.rbac2.unified.service.port.shared.result.RoleRefResult;
import java.util.List;

/**
 * 当前用户拥有的菜单权限及其按钮。
 *
 * @param id 菜单权限 ID
 * @param name 菜单名称
 * @param code 菜单权限标识
 * @param sourceRoles 授予该菜单的角色
 * @param buttons 拥有的按钮权限
 */
public record MyMenuResult(
    long id,
    String name,
    String code,
    List<RoleRefResult> sourceRoles,
    List<MyPermissionRefResult> buttons) {}
