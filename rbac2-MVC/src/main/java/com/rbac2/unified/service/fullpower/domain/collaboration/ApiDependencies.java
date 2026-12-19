package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.repository.ApiRepository;
import com.rbac2.unified.service.fullpower.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.fullpower.domain.repository.PermissionRepository;

/** 接口执行操作时使用的协作者。 */
public record ApiDependencies(
    ApiRepository apis,
    PermissionRepository permissions,
    BusinessApplicationRepository applications) {
}
