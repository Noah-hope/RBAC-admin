package com.rbac2.unified.service.port.auth.query;

/** 查询部门直属用户的筛选条件。 */
public record ListIdentityDepartmentUsersQuery(String keyword, long page, int pageSize) {
}
