package com.rbac2.unified.service.port.audit.query;

/** 按关键词查询管理范围内的操作日志。 */
public record ListOperationLogsQuery(
    int page,
    int pageSize,
    String keyword) {}
