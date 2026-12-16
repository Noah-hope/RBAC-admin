package com.rbac2.unified.service.port.constraint.query;

import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.common.ResourceStatus;

/** 查询授权约束列表的筛选条件。 */
public record ListConstraintsQuery(
    String keyword,
    TargetType targetType,
    String kind,
    ResourceStatus status,
    long page,
    int pageSize) {
}
