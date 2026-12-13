package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.gateway.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.domain.model.DepartmentTree;
import com.rbac2.unified.service.fullpower.domain.repository.ResourceRemovalRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;

/** 删除资源所需的引用检查、组织范围和审计。 */
public record ResourceRemovalDependencies(
    ResourceRemovalRepository repository,
    DepartmentTree directory,
    AuthorizationChanges constraints,
    OperationLogWriter audit) {}
