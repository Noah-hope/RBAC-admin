package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.gateway.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.domain.repository.ApplicationRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;

/** 应用和权限共用的持久化、约束及审计端口。 */
public record ApplicationDependencies(
    ApplicationRepository applications,
    AuthorizationChanges constraints,
    OperationLogWriter audit) {}
