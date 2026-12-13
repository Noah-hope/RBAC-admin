package com.rbac2.unified.infrastructure.fullpower.constraint;

import com.rbac2.unified.service.fullpower.domain.gateway.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.domain.gateway.ConstraintAuthorizationGateway;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.Relation;
import com.rbac2.unified.service.fullpower.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.port.constraint.ConstraintFailure;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Subject;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Violation;
import com.rbac2.unified.service.port.constraint.type.ConstraintType;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 在授权写入事务内协调启用规则校验及冲突响应。 */
@Service
@Profile("fullpower")
@RequiredArgsConstructor
public class FullPowerAuthorizationChangesAdapter implements AuthorizationChanges {
  private final AuthorizationRuleRepository rules;
  private final ConstraintAuthorizationGateway authorization;

  /** 在读取待变更的授权前持有现有权限中心行锁。 */
  public void lockChanges() {
    rules.lockChanges();
  }

  /** 用户角色写入仅影响用户-角色规则，部门管理员只可见范围内的冲突主体。 */
  public void validateAssignments(Set<Long> visibleDepartments) {
    validate(Relation.USER_ROLE, visibleDepartments);
  }

  /** 角色权限或继承变化可同时影响两类规则。 */
  public void validateRoleConfiguration() {
    validate(null, null);
  }

  private void validate(Relation affectedRelation, Set<Long> visibleDepartments) {
    List<Violation> violations = AuthorizationConstraints.violations(affectedRelation, rules, authorization).stream()
        .map(failure -> toResult(failure.rule(), failure.violation(), visibleDepartments)).toList();
    if (!violations.isEmpty()) {
      throw new ConstraintFailure(violations);
    }
  }

  /** 保留全部计数，同时按调用者范围隐藏不可见的用户快照。 */
  static Violation toResult(AuthorizationRule rule, AuthorizationRule.Violation violation, Set<Long> scope) {
    List<Subject> visible = violation.visibleTo(scope).stream()
        .map(subject -> new Subject(subject.id(), subject.name())).toList();
    return new Violation(rule.id(), rule.name(), ConstraintType.Type.valueOf(rule.type().name()),
        ConstraintType.Relation.valueOf(rule.relation().name()), rule.dependency() == null ? rule.memberIds() : null,
        violation.present(), rule.dependency() == null ? null : rule.dependency().dependentMemberId(),
        violation.missing(), visible, violation.subjects().size() - visible.size(), rule.limit(), violation.actual());
  }

  /** 规则配置仅向总管理员开放，冲突主体无需按部门过滤。 */
  @Override
  public void reject(AuthorizationRule rule, List<AuthorizationRule.Violation> violations) {
    throw new ConstraintFailure(violations.stream().map(item -> toResult(rule, item, null)).toList());
  }
}
