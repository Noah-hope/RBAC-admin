package com.rbac2.unified.service.port.request.query;

/** 按状态查询角色创建申请。 */
public record ListRoleCreationRequestsQuery(
    String status,
    int page,
    int size) {}
