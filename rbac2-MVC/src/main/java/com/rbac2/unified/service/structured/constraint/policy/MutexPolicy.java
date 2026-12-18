package com.rbac2.unified.service.structured.constraint.policy;

import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMemberEntity;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMemberEntity.MemberKind;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintRuleEntity;
import com.rbac2.unified.service.port.constraint.RuleSpec;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** 互斥策略限制每个持有者在组内最多拥有一项。 */
@Component
public class MutexPolicy implements ConstraintPolicy {
  @Override
  public Class<? extends RuleSpec> type() {
    return RuleSpec.Mutex.class;
  }

  @Override
  public Configuration encode(RuleSpec spec) {
    Map<Long, MemberKind> members = ((RuleSpec.Mutex) spec).memberIds().stream()
        .collect(Collectors.toMap(id -> id, id -> MemberKind.MEMBER));
    return new Configuration(members, null);
  }

  @Override
  public RuleSpec decode(ConstraintRuleEntity rule, List<ConstraintMemberEntity> members) {
    return new RuleSpec.Mutex(members.stream().map(ConstraintMemberEntity::getMemberId).sorted().toList());
  }

  @Override
  public String kind() {
    return "MUTEX";
  }

  @Override
  public String violation(ConstraintRuleEntity rule, List<ConstraintMemberEntity> members,
      Collection<Set<Long>> holders) {
    boolean conflict = holders.stream().anyMatch(ids -> members.stream()
        .filter(member -> ids.contains(member.getMemberId())).limit(2).count() > 1);
    return conflict ? "不能同时拥有多个互斥项" : null;
  }
}
