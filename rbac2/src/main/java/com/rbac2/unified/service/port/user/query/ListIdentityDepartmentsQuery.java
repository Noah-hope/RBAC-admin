package com.rbac2.unified.service.port.user.query;

/** 查询应用可见的直接下级部门。 */
public record ListIdentityDepartmentsQuery(
    String application,
    Long parentId,
    String keyword,
    int page,
    int pageSize) {}
