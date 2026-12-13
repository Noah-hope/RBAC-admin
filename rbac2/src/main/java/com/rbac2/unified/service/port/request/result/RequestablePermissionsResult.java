package com.rbac2.unified.service.port.request.result;

import java.util.List;

/**
 * 当前用户可申请权限的用例结果。
 *
 * @param applications 按应用分组的可申请权限
 */
public record RequestablePermissionsResult(List<RequestApplicationResult> applications) {}
