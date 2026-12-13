package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.repository.RoleRequestRepository;

/** 角色申请与实际角色创建共用授权锁和审计。 */
public record RoleCreationRequestDependencies(
    RoleRequestRepository requests,
    RoleDependencies role) {}
