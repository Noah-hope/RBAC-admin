package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.model.DepartmentTree;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;

/** 审计访问范围与失败记录端口。 */
public record OperationJournalDependencies(
    DepartmentTree departments,
    OperationLogWriter writer) {}
