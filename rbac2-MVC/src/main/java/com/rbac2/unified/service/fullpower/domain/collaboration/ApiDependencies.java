package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.gateway.PermissionCatalogGateway;
import com.rbac2.unified.service.fullpower.domain.repository.ApiRepository;

/** 接口执行操作时使用的协作者。 */
public record ApiDependencies(
    ApiRepository apis,
    PermissionCatalogGateway permissionCatalogGateway) {
}
