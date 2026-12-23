package com.rbac2.unified;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.rbac2.unified.infrastructure.persistence.entity.ConstraintRuleEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ConstraintMemberJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.ConstraintRuleJpaRepository;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.RuleConflict;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.error.BusinessException.ConstraintMember;
import com.rbac2.unified.service.port.error.BusinessException.ConstraintViolation;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.structured.constraint.StructuredConstraints;
import com.rbac2.unified.service.structured.constraint.policy.ConstraintPolicy;
import com.rbac2.unified.service.structured.role.StructuredGrants;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class StrategyExtensionTest {
  private static final String KIND = "TEST_ONLY";
  private static final RuleConflict CONFLICT = new RuleConflict(Set.of(1L), Set.of(4L), null, null);
  private static final ConstraintViolation VIOLATION = new ConstraintViolation(
      7L, "测试规则", TargetType.UR, KIND, 1, null, null, List.of(new ConstraintMember(4L, "角色甲")), null);

  @Test
  @DisplayName("BE-R16-01 Structured 校验流程按新标识选用注入策略")
  void structuredExtension() {
    var rules = mock(ConstraintRuleJpaRepository.class);
    var members = mock(ConstraintMemberJpaRepository.class);
    var grants = mock(StructuredGrants.class);
    var policy = mock(ConstraintPolicy.class);
    var rule = new ConstraintRuleEntity();
    rule.setName("测试规则");
    rule.setId(7L);
    rule.setKind(KIND);
    rule.setTargetType(TargetType.UR);
    when(rules.findByTargetTypeAndStatus(TargetType.UR, ResourceStatus.ACTIVE)).thenReturn(List.of(rule));
    when(policy.kind()).thenReturn(KIND);
    var assignments = Map.of(1L, Set.of(4L));
    when(grants.effectiveRoles(assignments)).thenReturn(assignments);
    when(grants.constraintMemberNames(TargetType.UR, Set.of(4L))).thenReturn(Map.of(4L, "角色甲"));
    when(policy.violation(rule, null, assignments)).thenReturn(CONFLICT);
    var checks = new StructuredConstraints(rules, members, grants, List.of(policy), null, null, null);
    assertThatThrownBy(() -> checks.validateUserRoleChanges(assignments))
        .isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.violations()).containsExactly(VIOLATION));
  }

  @Test
  @DisplayName("BE-R16-01 ddd 注入新策略后按作用关系分派")
  void dddExtension() {
    var policy = mock(com.rbac2.unified.service.ddd.domain.model.ConstraintPolicy.class);
    var active = com.rbac2.unified.service.ddd.domain.model.AuthorizationRule.restore(
        7L, "测试规则", KIND, TargetType.UR, ResourceStatus.ACTIVE, null, Set.of());
    var holders = Map.of(1L, Set.of(4L));
    when(policy.kind()).thenReturn(KIND);
    when(policy.evaluate(active, holders, holders)).thenReturn(List.of(CONFLICT));
    var checks = new com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints(List.of(policy));
    assertThat(checks.validateAuthorization(List.of(active), TargetType.UR, holders, holders, id -> "角色甲", null))
        .containsExactly(VIOLATION);
    assertThat(checks.validateAuthorization(List.of(active), TargetType.RP, holders, holders, id -> "角色甲", null))
        .isEmpty();
  }

  @Test
  @DisplayName("BE-R16-01 fullpower 注入新策略后按作用关系分派")
  void fullpowerExtension() {
    var policy = mock(com.rbac2.unified.service.fullpower.domain.model.ConstraintPolicy.class);
    var active = com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.restore(
        7L, "测试规则", KIND, TargetType.UR, ResourceStatus.ACTIVE, null, Set.of());
    var holders = Map.of(1L, Set.of(4L));
    when(policy.kind()).thenReturn(KIND);
    when(policy.evaluate(active, holders, holders)).thenReturn(List.of(CONFLICT));
    var checks = new com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints(List.of(policy));
    assertThat(checks.validateAuthorization(List.of(active), TargetType.UR, holders, holders, id -> "角色甲", null))
        .containsExactly(VIOLATION);
    assertThat(checks.validateAuthorization(List.of(active), TargetType.RP, holders, holders, id -> "角色甲", null))
        .isEmpty();
  }
}
