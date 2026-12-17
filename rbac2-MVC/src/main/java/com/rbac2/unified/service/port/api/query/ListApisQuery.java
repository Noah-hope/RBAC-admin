package com.rbac2.unified.service.port.api.query;

import com.rbac2.unified.service.port.common.RequestMethod;

/** 查询接口列表的筛选条件。 */
public record ListApisQuery(
    String keyword,
    Long permissionId,
    RequestMethod httpMethod,
    long page,
    int pageSize) {
}
