package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.fullpower.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.fullpower.domain.repository.PermissionRepository;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.UserRepository;

/** 角色执行操作时使用的协作者。 */
public record RoleDependencies(
    RoleRepository roles,
    AuthorizationRuleRepository rules,
    UserRepository users,
    PermissionRepository permissions,
    BusinessApplicationRepository applications,
    AuthorizationConstraints constraints) {
}
