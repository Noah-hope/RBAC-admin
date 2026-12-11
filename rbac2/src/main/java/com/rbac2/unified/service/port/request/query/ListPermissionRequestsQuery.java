package com.rbac2.unified.service.port.request.query;

/** 按查看方式和状态查询权限申请。 */
public record ListPermissionRequestsQuery(
    String mode,
    String status,
    int page,
    int size) {}
