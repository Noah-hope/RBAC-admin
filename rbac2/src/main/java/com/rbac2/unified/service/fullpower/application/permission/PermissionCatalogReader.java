package com.rbac2.unified.service.fullpower.application.permission;

import com.rbac2.unified.service.port.permission.result.PermissionCatalogResult;

/** 角色配置所需的权限登记读模型。 */
public interface PermissionCatalogReader {
  /** 读取完整目录，按应用与权限 ID 升序。 */
  PermissionCatalogResult read();
}
