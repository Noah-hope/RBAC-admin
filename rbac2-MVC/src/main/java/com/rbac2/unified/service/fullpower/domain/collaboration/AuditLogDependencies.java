package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.repository.AuditLogRepository;

/** 操作日志执行保存时使用的协作者。 */
public record AuditLogDependencies(
    AuditLogRepository logs) {
}
