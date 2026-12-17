package com.rbac2.unified.api.role.vo;

import com.rbac2.unified.service.port.common.ResourceStatus;
import java.util.List;

/** 角色基本信息、直接父角色和直接权限。 */
public record RoleVO(
    Long id,
    ResourceStatus status,
    String name,
    String description,
    List<Long> parentRoleIds,
    List<Long> permissionIds) {
}
