package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.gateway.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.domain.gateway.PendingPermissionRequests;
import com.rbac2.unified.service.fullpower.domain.model.DepartmentTree;
import com.rbac2.unified.service.fullpower.domain.model.PermissionSettlement;
import com.rbac2.unified.service.fullpower.domain.repository.PermissionRequestRepository;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;

/** 权限申请的审批范围、授权及结算端口。 */
public record PermissionRequestDependencies(
    PermissionRequestRepository requests,
    PendingPermissionRequests permissions,
    RoleRepository roles,
    DepartmentTree departments,
    AuthorizationChanges constraints,
    OperationLogWriter audit,
    PermissionSettlement settlement) {}
