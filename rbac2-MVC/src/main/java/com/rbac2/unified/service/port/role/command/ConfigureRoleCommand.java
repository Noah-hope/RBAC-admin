package com.rbac2.unified.service.port.role.command;

import java.util.List;

/** 父角色和直接权限按最终配置统一校验。 */
public record ConfigureRoleCommand(
    String name,
    String description,
    List<Long> parentRoleIds,
    List<Long> permissionIds) {
}
