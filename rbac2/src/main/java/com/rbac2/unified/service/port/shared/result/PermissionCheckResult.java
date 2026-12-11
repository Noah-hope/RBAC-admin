package com.rbac2.unified.service.port.shared.result;

/**
 * 前端权限检查的用例结果。
 *
 * @param allowed 拥有该权限时为 true
 */
public record PermissionCheckResult(boolean allowed) {}
