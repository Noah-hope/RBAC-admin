package com.rbac2.unified.service.port.auth.query;

/** 逐级查询部门的筛选条件。 */
public record ListIdentityDepartmentsQuery(
    Long parentId,
    String keyword,
    long page,
    int pageSize) {
}
