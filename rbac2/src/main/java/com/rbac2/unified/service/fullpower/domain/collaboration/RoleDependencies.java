package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.gateway.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.domain.model.PermissionSettlement;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;

/** 维护角色配置、授权约束和待处理申请。 */
public record RoleDependencies(
    RoleRepository roles,
    AuthorizationChanges constraints,
    PermissionSettlement requests,
    OperationLogWriter audit) {}
