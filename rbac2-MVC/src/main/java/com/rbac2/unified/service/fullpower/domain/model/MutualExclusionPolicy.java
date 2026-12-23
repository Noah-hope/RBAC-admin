package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.port.constraint.RuleConflict;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 授权规则的配置检查与持有关系校验。 */
public final class MutualExclusionPolicy implements ConstraintPolicy {
  @Override
  public String kind() {
    return AuthorizationRule.MUTEX;
  }

  @Override
  public void validateConfiguration(AuthorizationRule rule, List<AuthorizationRule> rules) {
    Set<Long> ids = rule.ids(AuthorizationRule.MemberKind.MEMBER);
    if (ids.size() < 2
        || ids.size() != rule.getMembers().size()
        || rule.getMaxCount() != null) {
      throw BusinessException.invalidInput("规则参数与约束类型不匹配");
    }
  }

  @Override
  public List<RuleConflict> evaluate(AuthorizationRule rule, Map<Long, Set<Long>> effective,
      Map<Long, Set<Long>> direct) {
    Set<Long> group = rule.ids(AuthorizationRule.MemberKind.MEMBER);
    Set<Long> holders = new HashSet<>();
    Set<Long> conflicting = new HashSet<>();
    for (Map.Entry<Long, Set<Long>> entry : effective.entrySet()) {
      List<Long> matches = entry.getValue().stream().filter(group::contains).toList();
      if (matches.size() > 1) {
        holders.add(entry.getKey());
        conflicting.addAll(matches);
      }
    }
    return holders.isEmpty() ? List.of() : List.of(new RuleConflict(holders, conflicting, null, null));
  }
}
