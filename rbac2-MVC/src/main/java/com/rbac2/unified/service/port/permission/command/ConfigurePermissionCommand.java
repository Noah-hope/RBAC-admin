package com.rbac2.unified.service.port.permission.command;

import com.rbac2.unified.service.port.permission.PermissionType;
import java.util.List;

/** 设置权限及完整接口集合，空集合表示解除关联。 */
public record ConfigurePermissionCommand(
    String name,
    String code,
    PermissionType type,
    Long parentId,
    List<Long> apiIds) {
}
