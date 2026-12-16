package com.rbac2.unified.service.port.app.query;

import com.rbac2.unified.service.port.common.ResourceStatus;

/** 查询接入应用列表的筛选条件。 */
public record ListApplicationsQuery(
    String keyword,
    ResourceStatus status,
    long page,
    int pageSize) {
}
