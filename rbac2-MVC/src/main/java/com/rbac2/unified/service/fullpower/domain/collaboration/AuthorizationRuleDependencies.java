package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.fullpower.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.fullpower.domain.repository.PermissionRepository;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.UserRepository;

/** 授权规则执行操作时使用的协作者。 */
public record AuthorizationRuleDependencies(
    AuthorizationRuleRepository rules,
    RoleRepository roles,
    PermissionRepository permissions,
    BusinessApplicationRepository applications,
    UserRepository users,
    AuthorizationConstraints constraints) {
}
