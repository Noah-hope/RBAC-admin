package com.rbac2.unified.api.permission.vo;

import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.permission.PermissionType;
import java.util.List;

/** 权限及关联接口，独立按钮和菜单的 parentId 为空。 */
public record PermissionVO(
    Long id,
    ResourceStatus status,
    Long applicationId,
    String name,
    String code,
    PermissionType type,
    Long parentId,
    List<Long> apiIds) {
}
