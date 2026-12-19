package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.gateway.ApplicationUsageGateway;
import com.rbac2.unified.service.fullpower.domain.gateway.PermissionCatalogGateway;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.fullpower.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.fullpower.domain.repository.LoginSessionRepository;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;

/** 接入应用执行操作时使用的协作者。 */
public record BusinessApplicationDependencies(
    BusinessApplicationRepository applications,
    LoginSessionRepository sessions,
    RoleRepository roles,
    AuthorizationRuleRepository rules,
    ApplicationUsageGateway usageGateway,
    PermissionCatalogGateway permissionCatalogGateway,
    AuthorizationConstraints constraints) {
}
