package com.rbac2.unified.service.fullpower.domain.gateway;

import com.rbac2.unified.service.fullpower.domain.model.PermissionCatalog;

/** 提供由权限和所属应用共同组成的权限目录。 */
public interface PermissionCatalogGateway {

  /** 加载全部配置，保留停用项，供领域模型判断有效权限。 */
  PermissionCatalog loadAll();
}
