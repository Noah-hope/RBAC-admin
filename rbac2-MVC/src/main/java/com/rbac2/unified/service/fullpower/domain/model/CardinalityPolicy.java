package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.port.constraint.RuleConflict;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 授权规则的配置检查与持有关系校验。 */
public final class CardinalityPolicy implements ConstraintPolicy {
  @Override
  public String kind() {
    return AuthorizationRule.CARDINALITY;
  }

  @Override
  public void validateConfiguration(AuthorizationRule rule, List<AuthorizationRule> rules) {
    Set<Long> ids = rule.ids(AuthorizationRule.MemberKind.MEMBER);
    if (rule.getMaxCount() == null
        || rule.getMaxCount() < 0
        || rule.getMembers().size() != 1
        || ids.size() != 1) {
      throw BusinessException.invalidInput("规则参数与约束类型不匹配");
    }
  }

  @Override
  public List<RuleConflict> evaluate(AuthorizationRule rule, Map<Long, Set<Long>> effective,
      Map<Long, Set<Long>> direct) {
    Set<Long> holders = holderIds(rule, effective, direct);
    return holders.size() > rule.getMaxCount()
        ? List.of(new RuleConflict(holders, rule.ids(AuthorizationRule.MemberKind.MEMBER), null, rule.getMaxCount()))
        : List.of();
  }

  /** UR 统计有效持有角色的用户，RP 统计直接获授权限的角色。 */
  static Set<Long> holderIds(AuthorizationRule rule, Map<Long, Set<Long>> effective,
      Map<Long, Set<Long>> direct) {
    Long member = rule.ids(AuthorizationRule.MemberKind.MEMBER).iterator().next();
    Map<Long, Set<Long>> assignments = rule.getTargetType() == TargetType.UR ? effective : direct;
    return assignments.entrySet().stream().filter(entry -> entry.getValue().contains(member))
        .map(Map.Entry::getKey).collect(Collectors.toUnmodifiableSet());
  }
}
