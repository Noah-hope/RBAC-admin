package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.gateway.PermissionCatalogGateway;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.fullpower.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.UserRepository;
import com.rbac2.unified.service.port.common.CurrentIdentityGateway;

/** 授权规则执行操作时使用的协作者。 */
public record AuthorizationRuleDependencies(
    AuthorizationRuleRepository rules,
    RoleRepository roles,
    UserRepository users,
    DepartmentRepository departments,
    CurrentIdentityGateway identity,
    PermissionCatalogGateway permissionCatalogGateway,
    AuthorizationConstraints constraints) {
}
