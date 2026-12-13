package com.rbac2.unified.service.fullpower.domain.gateway;

import com.rbac2.unified.service.fullpower.domain.model.PermissionCatalog;
import java.util.List;

/** 角色配置所需的权限登记读模型。 */
public interface PermissionCatalogReader {
  /** 读取完整目录，按应用与权限 ID 升序。 */
  List<PermissionCatalog.Application> read();
}
