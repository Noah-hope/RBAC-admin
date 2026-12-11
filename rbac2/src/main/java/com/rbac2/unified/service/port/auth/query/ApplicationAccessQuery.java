package com.rbac2.unified.service.port.auth.query;

/** 预览应用登录权和接口访问资格。 */
public record ApplicationAccessQuery(
    String applicationCode,
    String operationId,
    int page,
    int pageSize) {}
