package com.rbac2.unified.service.structured.constraint.policy;

import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMemberEntity.MemberKind;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMemberEntity;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintRuleEntity;
import com.rbac2.unified.service.port.constraint.RuleConflict;
import com.rbac2.unified.service.port.constraint.RuleSpec;
import java.util.HashSet;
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
  public RuleConflict violation(ConstraintRuleEntity rule, List<ConstraintMemberEntity> members,
      Map<Long, Set<Long>> assignments) {
    Set<Long> group = members.stream().map(ConstraintMemberEntity::getMemberId).collect(Collectors.toSet());
    Set<Long> holders = new HashSet<>();
    Set<Long> conflicting = new HashSet<>();
    for (Map.Entry<Long, Set<Long>> entry : assignments.entrySet()) {
      List<Long> matches = entry.getValue().stream().filter(group::contains).toList();
      if (matches.size() > 1) {
        holders.add(entry.getKey());
        conflicting.addAll(matches);
      }
    }
    return holders.isEmpty() ? null : new RuleConflict(holders, conflicting, null, null);
  }
}
