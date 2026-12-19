package com.rbac2.webflux.service.fullpower.domain.gateway;

import com.rbac2.webflux.service.fullpower.domain.model.PermissionCatalog;
import reactor.core.publisher.Mono;

/** 读取应用和所属权限，共同还原单应用权限目录。 */
public interface PermissionCatalogGateway {
  /** 保留停用项，由领域目录判断可用性。 */
  Mono<PermissionCatalog> load(String applicationCode);
}
