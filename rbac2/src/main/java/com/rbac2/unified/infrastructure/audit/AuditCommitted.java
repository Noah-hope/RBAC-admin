package com.rbac2.unified.infrastructure.audit;

/** 操作记录已经登记到当前业务事务的待投递队列。 */
public record AuditCommitted(long id) {}
