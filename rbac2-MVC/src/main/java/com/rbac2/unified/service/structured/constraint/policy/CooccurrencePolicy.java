package com.rbac2.unified.service.structured.constraint.policy;

import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMemberEntity.MemberKind;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMemberEntity;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintRuleEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ConstraintMemberJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.ConstraintRuleJpaRepository;
import com.rbac2.unified.service.port.constraint.RuleConflict;
import com.rbac2.unified.service.port.constraint.RuleSpec;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 共现策略维护依赖方向，配置时检查环，授权时检查所有前置项。 */
@Component
@RequiredArgsConstructor
public class CooccurrencePolicy implements ConstraintPolicy {
  private final ConstraintRuleJpaRepository rules;
  private final ConstraintMemberJpaRepository members;

  @Override
  public Class<? extends RuleSpec> type() {
    return RuleSpec.Cooccurrence.class;
  }

  @Override
  public Configuration encode(RuleSpec spec) {
    RuleSpec.Cooccurrence dependency = (RuleSpec.Cooccurrence) spec;
    if (dependency.requiredIds().contains(dependency.dependentId())) {
      throw BusinessException.conflict("共现不能依赖自身");
    }
    Map<Long, MemberKind> result = new HashMap<>();
    result.put(dependency.dependentId(), MemberKind.DEPENDENT);
    dependency.requiredIds().forEach(id -> result.put(id, MemberKind.REQUIRED));
    return new Configuration(result, null);
  }

  /** 从新前置项向下追溯。更新时旧边已被替换，不参与判环。 */
  @Override
  public void validateConfiguration(Long replacing, TargetType target, RuleSpec spec) {
    RuleSpec.Cooccurrence dependency = (RuleSpec.Cooccurrence) spec;
    List<Long> ids = rules.findAll().stream()
        .filter(rule -> rule.getTargetType() == target && !rule.getId().equals(replacing))
        .filter(rule -> kind().equals(rule.getKind())).map(ConstraintRuleEntity::getId).toList();
    if (ids.isEmpty()) {
      return;
    }
    Map<Long, List<ConstraintMemberEntity>> grouped = members.findByRuleIdIn(ids).stream()
        .collect(Collectors.groupingBy(ConstraintMemberEntity::getRuleId));
    Map<Long, Set<Long>> edges = new HashMap<>();
    for (List<ConstraintMemberEntity> group : grouped.values()) {
      RuleSpec.Cooccurrence existing = dependencyOf(group);
      edges.computeIfAbsent(existing.dependentId(), key -> new HashSet<>()).addAll(existing.requiredIds());
    }
    ArrayDeque<Long> pending = new ArrayDeque<>(dependency.requiredIds());
    Set<Long> seen = new HashSet<>();
    while (!pending.isEmpty()) {
      Long next = pending.removeFirst();
      if (next.equals(dependency.dependentId())) {
        throw BusinessException.conflict("共现关系不能成环");
      }
      if (seen.add(next)) {
        pending.addAll(edges.getOrDefault(next, Set.of()));
      }
    }
  }

  @Override
  public RuleSpec.Cooccurrence decode(ConstraintRuleEntity rule, List<ConstraintMemberEntity> members) {
    return dependencyOf(members);
  }

  /** 按成员用途还原依赖关系，供回显、判环和授权校验复用。 */
  private RuleSpec.Cooccurrence dependencyOf(List<ConstraintMemberEntity> members) {
    Long dependent = members.stream().filter(member -> member.getMemberKind() == MemberKind.DEPENDENT)
        .findFirst().orElseThrow().getMemberId();
    return new RuleSpec.Cooccurrence(dependent, members.stream().filter(m -> m.getMemberKind() == MemberKind.REQUIRED)
        .map(ConstraintMemberEntity::getMemberId).sorted().toList());
  }

  @Override
  public String kind() {
    return "COOCCURRENCE";
  }

  @Override
  public RuleConflict violation(ConstraintRuleEntity rule, List<ConstraintMemberEntity> members,
      Map<Long, Set<Long>> assignments) {
    RuleSpec.Cooccurrence dependency = dependencyOf(members);
    Long dependent = dependency.dependentId();
    List<Long> required = dependency.requiredIds();
    Set<Long> holders = new HashSet<>();
    Set<Long> missing = new HashSet<>();
    for (Map.Entry<Long, Set<Long>> entry : assignments.entrySet()) {
      Set<Long> owned = entry.getValue();
      if (owned.contains(dependent) && !owned.containsAll(required)) {
        holders.add(entry.getKey());
        required.stream().filter(id -> !owned.contains(id)).forEach(missing::add);
      }
    }
    return holders.isEmpty() ? null : new RuleConflict(holders, missing, dependent, null);
  }
}
