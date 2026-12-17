package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.port.common.Authorization;

/** 由目录装配的部门协作者。 */
public record DepartmentDependencies(
    DepartmentRepository departments,
    Authorization authorization) {
}
