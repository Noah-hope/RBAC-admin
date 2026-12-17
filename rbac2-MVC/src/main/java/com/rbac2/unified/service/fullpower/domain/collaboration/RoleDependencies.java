package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;

/** 由目录装配的角色协作者。 */
public record RoleDependencies(
    RoleRepository roles,
    AuthorizationRuleRepository rules) {
}
