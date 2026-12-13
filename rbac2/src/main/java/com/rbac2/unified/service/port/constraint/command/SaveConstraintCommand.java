package com.rbac2.unified.service.port.constraint.command;

import com.rbac2.unified.service.port.constraint.type.ConstraintType.Relation;
import com.rbac2.unified.service.port.constraint.type.ConstraintType.Type;
import com.rbac2.unified.service.shared.Cooccurrence;
import java.util.List;

/** 新建或完整替换规则的输入。 */
public record SaveConstraintCommand(
    String name,
    Type type,
    Relation relation,
    String status,
    List<Long> memberIds,
    Integer limit,
    Cooccurrence dependency) {}
