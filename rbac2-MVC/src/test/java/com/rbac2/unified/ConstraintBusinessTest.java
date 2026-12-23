package com.rbac2.unified;

import static com.rbac2.unified.service.port.constraint.TargetType.RP;
import static com.rbac2.unified.service.port.constraint.TargetType.UR;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMemberEntity;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintRuleEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ConstraintMemberJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.ConstraintRuleJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserRoleJpaRepository;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule;
import com.rbac2.unified.service.ddd.domain.model.CardinalityPolicy;
import com.rbac2.unified.service.ddd.domain.model.CooccurrencePolicy;
import com.rbac2.unified.service.ddd.domain.model.MutualExclusionPolicy;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.RuleConflict;
import com.rbac2.unified.service.port.constraint.RuleSpec;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.BusinessException.ConstraintMember;
import com.rbac2.unified.service.port.error.BusinessException.ConstraintViolation;
import com.rbac2.unified.service.port.error.ErrorCode;
import com.rbac2.unified.service.structured.constraint.StructuredConstraints;
import com.rbac2.unified.service.structured.constraint.policy.ConstraintPolicy;
import com.rbac2.unified.service.structured.constraint.policy.MutexPolicy;
import com.rbac2.unified.service.structured.role.StructuredGrants;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** 以同一份直接授权和有效授权检验三套业务策略。UR 的持有者是用户，RP 的持有者是角色。 */
class ConstraintBusinessTest {
  private static final long A = 11L;
  private static final long B = 12L;
  private static final long C = 13L;
  private static final Map<Long, String> NAMES = Map.of(A, "甲", B, "乙", C, "丙");
  private final ConstraintRuleJpaRepository rules = mock(ConstraintRuleJpaRepository.class);
  private final ConstraintMemberJpaRepository members = mock(ConstraintMemberJpaRepository.class);

  @ParameterizedTest(name = "{0} 上限 {1}，直接授权 {2}，有效授权 {3}")
  @MethodSource("cardinalityCases")
  @DisplayName("BE-R10-01、BE-R10-04、BE-R10-11、BE-R10-12 角色按有效持有者计数，权限只计直接持有者")
  void cardinality(TargetType target, int limit, Map<Long, Set<Long>> direct,
      Map<Long, Set<Long>> effective, Set<Long> holders) {
    check(holders.isEmpty() ? null : new RuleConflict(holders, Set.of(A), null, limit),
        structured(target, new com.rbac2.unified.service.structured.constraint.policy.CardinalityPolicy(),
            new RuleSpec.Cardinality(A, limit), direct, effective),
        new CardinalityPolicy().evaluate(AuthorizationRule.cardinality("上限", target, A, limit), effective, direct),
        new com.rbac2.unified.service.fullpower.domain.model.CardinalityPolicy().evaluate(
            com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.cardinality("上限", target, A, limit),
            effective, direct));
  }

  /** 只统计 A。最后三组中，4 号角色仅继承 A。 */
  private static Stream<Arguments> cardinalityCases() {
    Map<Long, Set<Long>> none = Map.of(1L, Set.of(B));
    Map<Long, Set<Long>> one = Map.of(1L, Set.of(A));
    Map<Long, Set<Long>> two = Map.of(1L, Set.of(A), 2L, Set.of(A));
    Map<Long, Set<Long>> three = Map.of(1L, Set.of(A), 2L, Set.of(A), 3L, Set.of(A));
    return Stream.of(
        arguments(UR, 0, none, none, Set.of()),
        arguments(UR, 0, one, one, Set.of(1L)),
        arguments(RP, 0, none, none, Set.of()),
        arguments(RP, 0, one, one, Set.of(1L)),
        arguments(UR, 1, one, one, Set.of()),
        arguments(UR, 1, two, two, Set.of(1L, 2L)),
        arguments(RP, 1, one, one, Set.of()),
        arguments(RP, 1, two, two, Set.of(1L, 2L)),
        arguments(UR, 1, Map.of(1L, Set.of(A), 2L, Set.of(B)), Map.of(1L, Set.of(A), 2L, Set.of(A, B)), Set.of(1L, 2L)),
        arguments(RP, 2, one, Map.of(1L, Set.of(A), 4L, Set.of(A)), Set.of()),
        arguments(RP, 2, two, Map.of(1L, Set.of(A), 2L, Set.of(A), 4L, Set.of(A)), Set.of()),
        arguments(RP, 2, three, Map.of(1L, Set.of(A), 2L, Set.of(A), 3L, Set.of(A), 4L, Set.of(A)), Set.of(1L, 2L, 3L)));
  }

  @ParameterizedTest(name = "{0} 直接拥有 {1}，实际生效 {2}")
  @MethodSource("mutexCases")
  @DisplayName("BE-R10-02、BE-R10-05 每名持有者在同一互斥组中最多拥有一个有效成员")
  void mutex(TargetType target, Set<Long> assigned, Set<Long> active, boolean allowed) {
    Map<Long, Set<Long>> direct = Map.of(1L, assigned, 2L, Set.of(B));
    Map<Long, Set<Long>> effective = Map.of(1L, active, 2L, Set.of(B));
    check(allowed ? null : new RuleConflict(Set.of(1L), Set.of(A, B), null, null),
        structured(target, new MutexPolicy(), new RuleSpec.Mutex(List.of(A, B)), direct, effective),
        new MutualExclusionPolicy().evaluate(AuthorizationRule.mutex("互斥", target, Set.of(A, B)), effective, direct),
        new com.rbac2.unified.service.fullpower.domain.model.MutualExclusionPolicy().evaluate(
            com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.mutex("互斥", target, Set.of(A, B)),
            effective, direct));
  }

  /** 组外的 C 和另一持有者的 B 均不占用当前持有者的互斥名额。 */
  private static Stream<Arguments> mutexCases() {
    return Stream.of(UR, RP).flatMap(target -> Stream.of(
        arguments(target, Set.of(C), Set.of(C), true),
        arguments(target, Set.of(A), Set.of(A), true),
        arguments(target, Set.of(A, B), Set.of(A, B), false),
        arguments(target, Set.of(A), Set.of(A, B), false),
        arguments(target, Set.of(A, B), Set.of(A), true)));
  }

  @ParameterizedTest(name = "{0} 直接拥有 {1}，实际生效 {2}")
  @MethodSource("cooccurrenceCases")
  @DisplayName("BE-R10-03、BE-R10-06、BE-R10-13、BE-R10-14 依赖项生效时须同时具备两个有效前置项")
  void cooccurrence(TargetType target, Set<Long> assigned, Set<Long> active, Set<Long> missing) {
    Map<Long, Set<Long>> direct = Map.of(1L, assigned, 2L, Set.of(B, C));
    Map<Long, Set<Long>> effective = Map.of(1L, active, 2L, Set.of(B, C));
    check(missing.isEmpty() ? null : new RuleConflict(Set.of(1L), missing, A, null),
        structured(target, new com.rbac2.unified.service.structured.constraint.policy.CooccurrencePolicy(rules, members),
            new RuleSpec.Cooccurrence(A, List.of(B, C)), direct, effective),
        new CooccurrencePolicy().evaluate(AuthorizationRule.requires("共现", target, A, Set.of(B, C)), effective, direct),
        new com.rbac2.unified.service.fullpower.domain.model.CooccurrencePolicy().evaluate(
            com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.requires("共现", target, A, Set.of(B, C)),
            effective, direct));
  }

  /** A 依赖 B 和 C。继承可补齐前置项，其他持有者的权限或角色不能补齐。 */
  private static Stream<Arguments> cooccurrenceCases() {
    return Stream.of(UR, RP).flatMap(target -> Stream.of(
        arguments(target, Set.of(B), Set.of(B), Set.of()),
        arguments(target, Set.of(A), Set.of(A), Set.of(B, C)),
        arguments(target, Set.of(A, B), Set.of(A, B), Set.of(C)),
        arguments(target, Set.of(A, C), Set.of(A, C), Set.of(B)),
        arguments(target, Set.of(A, B, C), Set.of(A, B, C), Set.of()),
        arguments(target, Set.of(A, B), Set.of(A, B, C), Set.of()),
        arguments(target, Set.of(A, B, C), Set.of(A, B), Set.of(C))));
  }

  /** 为结构化实现提供规则和授权快照，由实际校验流程选择直接集合或有效集合。 */
  private List<ConstraintViolation> structured(TargetType target, ConstraintPolicy policy, RuleSpec spec,
      Map<Long, Set<Long>> direct, Map<Long, Set<Long>> effective) {
    ConstraintPolicy.Configuration config = policy.encode(spec);
    ConstraintRuleEntity rule = new ConstraintRuleEntity();
    rule.setId(1L);
    rule.setName("测试规则");
    rule.setKind(policy.kind());
    rule.setTargetType(target);
    rule.setStatus(ResourceStatus.ACTIVE);
    rule.setMaxCount(config.maxCount());
    when(rules.findByTargetTypeAndStatus(target, ResourceStatus.ACTIVE)).thenReturn(List.of(rule));
    when(members.findByRuleIdIn(List.of(rule.getId()))).thenReturn(config.members().entrySet().stream()
        .map(entry -> new ConstraintMemberEntity(rule.getId(), entry.getKey(), entry.getValue())).toList());
    StructuredGrants grants = mock(StructuredGrants.class);
    when(grants.constraintMemberNames(eq(target), anySet())).thenReturn(NAMES);
    StructuredConstraints constraints = new StructuredConstraints(rules, members, grants, List.of(policy),
        mock(UserJpaRepository.class), mock(UserRoleJpaRepository.class), mock(ProtectedData.class));
    try {
      if (target == UR) {
        when(grants.effectiveRoles(direct)).thenReturn(effective);
        constraints.validateUserRoleChanges(direct);
      } else {
        when(grants.directPermissionsByRole()).thenReturn(direct);
        when(grants.effectivePermissionsByRole(direct)).thenReturn(effective);
        constraints.validateRolePermissions();
      }
      return List.of();
    } catch (BusinessException ex) {
      assertThat(ex.errorCode()).isEqualTo(ErrorCode.CONSTRAINT_VIOLATION);
      assertThat(ex.violations()).extracting(ConstraintViolation::ruleId).containsExactly(rule.getId());
      return ex.violations();
    }
  }

  /** 三套策略应识别相同的冲突对象和成员，授权失败时不附带持有者名单。 */
  private static void check(RuleConflict expected, List<ConstraintViolation> structured,
      List<RuleConflict> ddd, List<RuleConflict> fullPower) {
    if (expected == null) {
      assertThat(structured).as("Structured").isEmpty();
      assertThat(ddd).as("DDD").isEmpty();
      assertThat(fullPower).as("FullPower").isEmpty();
      return;
    }
    assertThat(ddd).as("DDD").containsExactly(expected);
    assertThat(fullPower).as("FullPower").containsExactly(expected);
    assertThat(structured).as("Structured").hasSize(1);
    ConstraintViolation item = structured.getFirst();
    assertThat(item.count()).isEqualTo(expected.holderIds().size());
    assertThat(item.maxCount()).isEqualTo(expected.maxCount());
    Long dependent = expected.dependentId();
    assertThat(item.dependent()).isEqualTo(dependent == null ? null : new ConstraintMember(dependent, NAMES.get(dependent)));
    assertThat(item.members()).containsExactlyInAnyOrderElementsOf(expected.memberIds().stream()
        .map(id -> new ConstraintMember(id, NAMES.get(id))).toList());
    assertThat(item.visibleHolders()).isNull();
  }
}
