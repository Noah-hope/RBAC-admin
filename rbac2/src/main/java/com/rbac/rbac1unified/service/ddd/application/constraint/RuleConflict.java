package com.rbac.rbac1unified.service.ddd.application.constraint;

import com.rbac.rbac1unified.service.ddd.domain.constraint.AuthorizationConstraints.Violation;
import java.util.List;
import lombok.Getter;

/** 在应用层保留可见的冲突详情，交由接口边界翻译。 */
@Getter
public final class RuleConflict extends RuntimeException {
  private final List<VisibleViolation> violations;

  /** 保存经过管理范围检查的规则冲突。 */
  public RuleConflict(List<VisibleViolation> violations) {
    this.violations = List.copyOf(violations);
  }

  /** 用户主体已按管理范围过滤，其余主体沿用领域结果。 */
  public record VisibleViolation(Violation violation, int omittedSubjects) {}
}
