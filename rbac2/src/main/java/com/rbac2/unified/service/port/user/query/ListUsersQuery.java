package com.rbac2.unified.service.port.user.query;

/** 查询管理范围内的用户及所属部门。 */
public record ListUsersQuery(
    Long departmentId,
    String keyword,
    boolean includeDepartmentName,
    int page,
    int pageSize) {}
