package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.fullpower.domain.repository.PermissionRepository;

/** 由目录装配的接入应用协作者。 */
public record BusinessApplicationDependencies(
    BusinessApplicationRepository applications,
    PermissionRepository permissions) {
}
