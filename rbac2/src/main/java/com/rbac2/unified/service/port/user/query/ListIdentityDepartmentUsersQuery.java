package com.rbac2.unified.service.port.user.query;

/** 查询应用可见的部门用户。 */
public record ListIdentityDepartmentUsersQuery(
    String application,
    long departmentId,
    String keyword,
    int page,
    int pageSize) {}
