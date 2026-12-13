package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.gateway.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.domain.gateway.ConstraintAuthorizationGateway;
import com.rbac2.unified.service.fullpower.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;

/** 规则存取、存量授权校验、冲突响应及审计。 */
public record AuthorizationRuleDependencies(
    AuthorizationRuleRepository rules,
    ConstraintAuthorizationGateway authorization,
    AuthorizationChanges changes,
    OperationLogWriter audit) {}
