package com.rbac2.unified.service.port.constraint;

import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Violation;
import java.util.List;
import lombok.Getter;

/** 一个事务违反了至少一条授权约束。 */
@Getter
public final class ConstraintFailure extends RuntimeException {
  private final List<Violation> violations;

  /** 保存经过管理范围过滤的冲突信息。 */
  public ConstraintFailure(List<Violation> violations) {
    super("本次操作违反授权约束，请调整配置后重试。");
    this.violations = List.copyOf(violations);
  }
}
