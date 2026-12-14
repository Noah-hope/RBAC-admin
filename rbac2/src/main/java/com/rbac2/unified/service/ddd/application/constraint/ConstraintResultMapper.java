package com.rbac2.unified.service.ddd.application.constraint;

import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints.ScopedViolation;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints.Violation;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule;
import com.rbac2.unified.service.port.constraint.ConstraintFailure;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;
import com.rbac2.unified.service.port.constraint.type.ConstraintType;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** 将领域校验结果转换为共享约束错误。 */
@Component
@Profile("ddd")
public class ConstraintResultMapper {
  /** 将领域冲突映射为约束错误，只输出允许展示的主体。 */
  public void rejectIfAny(List<ScopedViolation> failures) {
    if (!failures.isEmpty()) {
      throw new ConstraintFailure(failures.stream().map(scoped -> {
        Violation failure = scoped.violation();
        AuthorizationRule rule = failure.rule();
        Long dependent = rule.getDependency() == null ? null : rule.getDependency().dependentMemberId();
        return new ConstraintResult.Violation(rule.getId(), rule.getName(), ConstraintType.Type.valueOf(rule.getType().name()),
            ConstraintType.Relation.valueOf(rule.getRelation().name()), dependent == null ? rule.getMemberIds() : null,
            failure.present(), dependent, failure.missing(), scoped.visibleSubjects().stream()
                .map(subject -> new ConstraintResult.Subject(subject.id(), subject.name())).toList(),
            scoped.omittedCount(), rule.getLimit(), failure.actual());
      }).toList());
    }
  }
}
