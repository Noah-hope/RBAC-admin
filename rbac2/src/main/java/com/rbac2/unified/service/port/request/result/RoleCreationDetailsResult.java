package com.rbac2.unified.service.port.request.result;

import com.rbac2.unified.service.port.role.result.EffectivePermissionResult;
import java.util.List;

/**
 * 角色创建申请及按申请配置计算的有效权限。
 *
 * @param request 申请本身
 * @param effectivePermissions 按申请配置计算的有效权限
 */
public record RoleCreationDetailsResult(
    RoleCreationRequestResult request,
    List<EffectivePermissionResult> effectivePermissions) {}
