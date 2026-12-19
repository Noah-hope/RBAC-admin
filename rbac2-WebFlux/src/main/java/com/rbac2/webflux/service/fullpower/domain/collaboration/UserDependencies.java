package com.rbac2.webflux.service.fullpower.domain.collaboration;

import com.rbac2.webflux.service.fullpower.domain.gateway.PermissionCatalogGateway;
import com.rbac2.webflux.service.fullpower.domain.repository.ApiRepository;
import com.rbac2.webflux.service.fullpower.domain.repository.RoleRepository;

/** 用户鉴权所需的领域协作者。 */
public record UserDependencies(
    RoleRepository roles,
    ApiRepository apis,
    PermissionCatalogGateway permissions) {
}
