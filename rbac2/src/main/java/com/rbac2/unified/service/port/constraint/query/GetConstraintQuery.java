package com.rbac2.unified.service.port.constraint.query;

/** 查询规则详情及基数占用。 */
public record GetConstraintQuery(
    long id,
    int page,
    int pageSize) {}
