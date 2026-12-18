package com.rbac2.unified.service.structured.constraint.policy;

import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMemberEntity;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMemberEntity.MemberKind;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintRuleEntity;
import com.rbac2.unified.service.port.constraint.RuleSpec;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Usage;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.springframework.stereotype.Component;

/** 基数策略按单个成员统计持有者。 */
@Component
public class CardinalityPolicy implements ConstraintPolicy {
  @Override
  public Class<? extends RuleSpec> type() {
    return RuleSpec.Cardinality.class;
  }

  @Override
  public Configuration encode(RuleSpec spec) {
    RuleSpec.Cardinality limit = (RuleSpec.Cardinality) spec;
    return new Configuration(Map.of(limit.memberId(), MemberKind.MEMBER), limit.maxCount());
  }

  @Override
  public Usage usage(RuleSpec spec, Function<Long, Usage> lookup) {
    return lookup.apply(((RuleSpec.Cardinality) spec).memberId());
  }

  @Override
  public RuleSpec decode(ConstraintRuleEntity rule, List<ConstraintMemberEntity> members) {
    return new RuleSpec.Cardinality(members.getFirst().getMemberId(), rule.getMaxCount());
  }

  @Override
  public String kind() {
    return "CARDINALITY";
  }

  @Override
  public boolean global() {
    return true;
  }

  @Override
  public String violation(ConstraintRuleEntity rule, List<ConstraintMemberEntity> members,
      Collection<Set<Long>> holders) {
    Long role = members.getFirst().getMemberId();
    long count = holders.stream().filter(ids -> ids.contains(role)).count();
    return count > rule.getMaxCount() ? "持有数量超过上限 " + rule.getMaxCount() : null;
  }
}
