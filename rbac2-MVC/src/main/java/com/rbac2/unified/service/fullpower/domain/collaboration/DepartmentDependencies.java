package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.port.department.DepartmentUsageGateway;

/** 部门执行操作时使用的协作者。 */
public record DepartmentDependencies(
    DepartmentRepository departments,
    DepartmentUsageGateway usageGateway) {
}
