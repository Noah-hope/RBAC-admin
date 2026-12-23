package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.port.constraint.RuleConflict;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 授权规则的配置检查与持有关系校验。 */
public final class CooccurrencePolicy implements ConstraintPolicy {
  @Override
  public String kind() {
    return AuthorizationRule.COOCCURRENCE;
  }

  @Override
  public void validateConfiguration(AuthorizationRule rule, List<AuthorizationRule> rules) {
    Set<Long> ids = rule.ids(AuthorizationRule.MemberKind.MEMBER);
    if (!ids.isEmpty()
        || rule.getMaxCount() != null
        || rule.ids(AuthorizationRule.MemberKind.DEPENDENT).size() != 1
        || rule.ids(AuthorizationRule.MemberKind.REQUIRED).isEmpty()) {
      throw BusinessException.invalidInput("规则参数与约束类型不匹配");
    }
    Long start = rule.ids(AuthorizationRule.MemberKind.DEPENDENT).iterator().next();
    ArrayDeque<Long> queue = new ArrayDeque<>(rule.ids(AuthorizationRule.MemberKind.REQUIRED));
    Set<Long> seen = new HashSet<>();
    while (!queue.isEmpty()) {
      Long next = queue.removeFirst();
      if (start.equals(next)) {
        throw BusinessException.conflict("共现关系不能成环");
      }
      if (seen.add(next)) {
        rules.stream().filter(r -> r.getTargetType() == rule.getTargetType() && kind().equals(r.getKind()))
            .filter(r -> r.ids(AuthorizationRule.MemberKind.DEPENDENT).contains(next))
            .forEach(r -> queue.addAll(r.ids(AuthorizationRule.MemberKind.REQUIRED)));
      }
    }
  }

  @Override
  public List<RuleConflict> evaluate(AuthorizationRule rule, Map<Long, Set<Long>> effective,
      Map<Long, Set<Long>> direct) {
    Long dependent = rule.ids(AuthorizationRule.MemberKind.DEPENDENT).iterator().next();
    Set<Long> required = rule.ids(AuthorizationRule.MemberKind.REQUIRED);
    Set<Long> holders = new HashSet<>();
    Set<Long> missing = new HashSet<>();
    for (Map.Entry<Long, Set<Long>> entry : effective.entrySet()) {
      Set<Long> owned = entry.getValue();
      if (owned.contains(dependent) && !owned.containsAll(required)) {
        holders.add(entry.getKey());
        required.stream().filter(id -> !owned.contains(id)).forEach(missing::add);
      }
    }
    return holders.isEmpty() ? List.of() : List.of(new RuleConflict(holders, missing, dependent, null));
  }
}
