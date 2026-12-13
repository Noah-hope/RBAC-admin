package com.rbac2.unified.service.port.permission.result;

import java.util.List;

/**
 * 权限目录的用例结果：全部应用及其权限。
 *
 * @param applications 各应用及其权限
 */
public record PermissionCatalogResult(List<CatalogApplicationResult> applications) {}
