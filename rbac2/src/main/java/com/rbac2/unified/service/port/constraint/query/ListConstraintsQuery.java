package com.rbac2.unified.service.port.constraint.query;

import com.rbac2.unified.service.port.constraint.type.ConstraintType.Relation;
import com.rbac2.unified.service.port.constraint.type.ConstraintType.Type;

/** 按类型、关系及状态查询约束。 */
public record ListConstraintsQuery(
    Type type,
    Relation relation,
    String status,
    int page,
    int pageSize) {}
