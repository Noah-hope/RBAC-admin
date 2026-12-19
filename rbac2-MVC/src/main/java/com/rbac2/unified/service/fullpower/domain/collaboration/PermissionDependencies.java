package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.gateway.PermissionCatalogGateway;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.fullpower.domain.repository.ApiRepository;
import com.rbac2.unified.service.fullpower.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.PermissionRepository;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.permission.PermissionUsageGateway;

/** 权限执行操作时使用的协作者。 */
public record PermissionDependencies(
    PermissionRepository permissions,
    AuthorizationRuleRepository rules,
    ApiRepository apis,
    RoleRepository roles,
    PermissionUsageGateway usageGateway,
    PermissionCatalogGateway permissionCatalogGateway,
    AuthorizationConstraints constraints) {
}
