package com.rbac2.unified.service.port.permission.result;

import com.rbac2.unified.service.port.request.result.PermissionSummaryResult;
import java.util.List;

/**
 * 权限目录中的一个应用。
 *
 * @param id 应用 ID
 * @param name 应用名称
 * @param code 应用标识
 * @param permissions 该应用的全部权限
 */
public record CatalogApplicationResult(
    long id, String name, String code, List<PermissionSummaryResult> permissions) {}
