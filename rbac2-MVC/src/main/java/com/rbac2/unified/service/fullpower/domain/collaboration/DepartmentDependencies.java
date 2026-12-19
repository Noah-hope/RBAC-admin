package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.gateway.DepartmentUsageGateway;
import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;

/** 部门执行操作时使用的协作者。 */
public record DepartmentDependencies(
    DepartmentRepository departments,
    DepartmentUsageGateway usageGateway) {
}
