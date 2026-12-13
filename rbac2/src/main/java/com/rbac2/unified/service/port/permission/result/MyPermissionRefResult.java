package com.rbac2.unified.service.port.permission.result;

import com.rbac2.unified.service.port.shared.result.RoleRefResult;
import java.util.List;

/**
 * 当前用户拥有的按钮权限。
 *
 * @param id 权限 ID
 * @param name 权限名称
 * @param code 权限标识
 * @param sourceRoles 授予该权限的角色
 */
public record MyPermissionRefResult(long id, String name, String code, List<RoleRefResult> sourceRoles) {}
