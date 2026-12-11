package com.rbac2.unified.service.port.app.query;

/** 分页查询已登记的应用。 */
public record ListApplicationsQuery(
    int page,
    int pageSize) {}
