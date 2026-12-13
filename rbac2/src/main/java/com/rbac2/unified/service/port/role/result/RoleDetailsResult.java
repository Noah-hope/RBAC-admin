package com.rbac2.unified.service.port.role.result;

import com.rbac2.unified.service.port.permission.result.AuthorizationResult;
import com.rbac2.unified.service.port.shared.result.RoleRefResult;
import java.util.List;

/**
 * 角色详情的用例结果。
 *
 * @param id 角色 ID
 * @param name 角色名称
 * @param description 角色说明
 * @param applications 各应用的权限数量
 * @param roleType 角色类型
 * @param inheritedRoles 直接父角色
 * @param inheritedByRoles 直接子角色
 * @param directPermissionCount 直接权限数
 * @param effectivePermissionCount 有效权限数
 * @param permissionIds 直接权限 ID
 * @param effectivePermissions 有效权限及其来源
 * @param assignedUserCount 直接分配该角色的用户数
 */
public record RoleDetailsResult(
    long id,
    String name,
    String description,
    List<RoleApplicationSummaryResult> applications,
    String roleType,
    List<RoleRefResult> inheritedRoles,
    List<RoleRefResult> inheritedByRoles,
    int directPermissionCount,
    int effectivePermissionCount,
    List<Long> permissionIds,
    List<EffectivePermissionResult> effectivePermissions,
    long assignedUserCount, String status, List<AuthorizationResult.Application> authorizedApplications) {
  public RoleDetailsResult(long id, String name, String description, List<RoleApplicationSummaryResult> applications,
                       String roleType, List<RoleRefResult> inheritedRoles, List<RoleRefResult> inheritedByRoles,
                       int directPermissionCount, int effectivePermissionCount, List<Long> permissionIds,
                       List<EffectivePermissionResult> effectivePermissions, long assignedUserCount) {
    this(id, name, description, applications, roleType, inheritedRoles, inheritedByRoles, directPermissionCount,
        effectivePermissionCount, permissionIds, effectivePermissions, assignedUserCount, "ACTIVE", List.of());
  }

  /** 附上 RBAC2 的资源状态和应用授权明细。 */
  public RoleDetailsResult withAuthorization(String status, List<AuthorizationResult.Application> details) {
    return new RoleDetailsResult(id, name, description, applications, roleType, inheritedRoles, inheritedByRoles,
        directPermissionCount, effectivePermissionCount, permissionIds, effectivePermissions, assignedUserCount,
        status, details);
  }
}
