package com.rbac2.unified.service.port.role.result;

import com.rbac2.unified.service.port.common.PermissionGrantResult;
import java.util.List;

/** 指定角色直接配置和继承的权限，角色基本信息和父角色另见 RoleResult。 */
public record RoleAuthorizationResult(List<PermissionGrantResult> permissions) {
}
