package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.model.DepartmentTree;
import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;

/** 部门持久化、组织树校验和审计。 */
public record DepartmentDependencies(
    DepartmentRepository departments,
    DepartmentTree tree,
    OperationLogWriter audit) {}
