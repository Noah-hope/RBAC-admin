package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.repository.ApiRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;

/** 登记接口并记录应用级审计。 */
public record ApiDependencies(
    ApiRepository registry,
    OperationLogWriter audit) {}
