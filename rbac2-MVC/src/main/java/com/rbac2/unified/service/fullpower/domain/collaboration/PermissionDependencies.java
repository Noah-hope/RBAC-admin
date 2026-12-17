package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.PermissionRepository;

/** 由目录装配的权限协作者。 */
public record PermissionDependencies(
    PermissionRepository permissions,
    AuthorizationRuleRepository rules) {
}
