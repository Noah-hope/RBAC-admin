package com.rbac2.unified.service.port.role.query;

import com.rbac2.unified.service.port.common.ResourceStatus;

/** 查询角色列表的筛选条件。 */
public record ListRolesQuery(String keyword, ResourceStatus status, long page, int pageSize) {
}
