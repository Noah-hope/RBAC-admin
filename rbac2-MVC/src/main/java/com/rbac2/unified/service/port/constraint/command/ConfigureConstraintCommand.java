package com.rbac2.unified.service.port.constraint.command;

import com.rbac2.unified.service.port.constraint.RuleSpec;
import com.rbac2.unified.service.port.constraint.TargetType;

/** 新增与修改时提交完整规则，状态单独调整。 */
public record ConfigureConstraintCommand(String name, TargetType targetType, RuleSpec rule) {
}
