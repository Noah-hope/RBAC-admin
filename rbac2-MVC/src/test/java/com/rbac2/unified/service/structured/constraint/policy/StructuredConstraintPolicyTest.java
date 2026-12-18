package com.rbac2.unified.service.structured.constraint.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMemberEntity;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMemberEntity.MemberKind;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintRuleEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ConstraintMemberJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.ConstraintRuleJpaRepository;
import com.rbac2.unified.service.port.constraint.RuleSpec;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Usage;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 直接验证策略对规则参数、持有量和跨规则依赖的处理。 */
class StructuredConstraintPolicyTest {
  private final ConstraintRuleJpaRepository rules = mock(ConstraintRuleJpaRepository.class);
  private final ConstraintMemberJpaRepository members = mock(ConstraintMemberJpaRepository.class);
  private final CooccurrencePolicy dependency = new CooccurrencePolicy(rules, members);

  @Test
  @DisplayName("基数策略保存上限，只查询指定成员的持有量")
  void cardinalityUsage() {
    ConstraintPolicy policy = new CardinalityPolicy();
    RuleSpec spec = new RuleSpec.Cardinality(7L, 3);
    ConstraintPolicy.Configuration config = policy.encode(spec);
    assertThat(config.maxCount()).isEqualTo(3);
    assertThat(config.members()).isEqualTo(Map.of(7L, MemberKind.MEMBER));
    Usage usage = new Usage(2, List.of());
    assertThat(policy.usage(spec, id -> {
      assertThat(id).isEqualTo(7L);
      return usage;
    })).isEqualTo(usage);
  }

  @Test
  @DisplayName("互斥和共现不写入基数上限，也不触发持有人查询")
  void noUsageForOtherPolicies() {
    ConstraintPolicy mutex = new MutexPolicy();
    RuleSpec group = new RuleSpec.Mutex(List.of(1L, 2L));
    RuleSpec prerequisite = new RuleSpec.Cooccurrence(1L, List.of(2L));
    assertThat(mutex.encode(group).members()).isEqualTo(Map.of(1L, MemberKind.MEMBER, 2L, MemberKind.MEMBER));
    assertThat(dependency.encode(prerequisite).members())
        .isEqualTo(Map.of(1L, MemberKind.DEPENDENT, 2L, MemberKind.REQUIRED));
    for (ConstraintPolicy policy : List.of(mutex, dependency)) {
      RuleSpec spec = policy == mutex ? group : prerequisite;
      assertThat(policy.encode(spec).maxCount()).isNull();
      assertThat(policy.usage(spec, id -> {
        throw new AssertionError("不应查询持有人");
      })).isNull();
    }
  }

  @Test
  @DisplayName("共现拒绝间接环，替换旧规则和跨关系配置时排除无关依赖")
  void transitiveCycle() {
    when(rules.findAll()).thenReturn(List.of(rule(10L), rule(20L)));
    List<ConstraintMemberEntity> first = List.of(
        new ConstraintMemberEntity(10L, 1L, MemberKind.DEPENDENT),
        new ConstraintMemberEntity(10L, 2L, MemberKind.REQUIRED));
    when(members.findByRuleIdIn(List.of(10L, 20L))).thenReturn(List.of(first.getFirst(), first.getLast(),
        new ConstraintMemberEntity(20L, 2L, MemberKind.DEPENDENT),
        new ConstraintMemberEntity(20L, 3L, MemberKind.REQUIRED)));
    when(members.findByRuleIdIn(List.of(10L))).thenReturn(first);
    RuleSpec spec = new RuleSpec.Cooccurrence(3L, List.of(1L));
    assertThatThrownBy(() -> dependency.validateConfiguration(null, TargetType.UR, spec))
        .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.CONFLICT));
    dependency.validateConfiguration(20L, TargetType.UR, spec);
    dependency.validateConfiguration(null, TargetType.RP, spec);
  }

  private ConstraintRuleEntity rule(Long id) {
    ConstraintRuleEntity rule = new ConstraintRuleEntity();
    rule.setId(id);
    rule.setTargetType(TargetType.UR);
    rule.setKind(dependency.kind());
    return rule;
  }
}
