package com.rbac2.unified.service.port.user.query;

import com.rbac2.unified.service.port.common.ResourceStatus;

/** 查询用户列表的筛选条件。请求未指定 includeChildren 时，API 层传入 false。 */
public record ListUsersQuery(
    String keyword,
    Long departmentId,
    boolean includeChildren,
    Long roleId,
    ResourceStatus status,
    long page,
    int pageSize) {
}
