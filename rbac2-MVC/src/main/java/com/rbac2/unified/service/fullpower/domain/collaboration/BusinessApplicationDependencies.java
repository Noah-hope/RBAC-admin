package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.fullpower.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.fullpower.domain.repository.LoginSessionRepository;
import com.rbac2.unified.service.fullpower.domain.repository.PermissionRepository;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;

/** 接入应用执行操作时使用的协作者。 */
public record BusinessApplicationDependencies(
    BusinessApplicationRepository applications,
    LoginSessionRepository sessions,
    PermissionRepository permissions,
    RoleRepository roles,
    AuthorizationRuleRepository rules,
    AuthorizationConstraints constraints) {
}
