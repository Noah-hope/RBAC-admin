package com.rbac2.unified.service.structured.constraint;

import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMemberEntity;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintRuleEntity;
import com.rbac2.unified.infrastructure.persistence.entity.UserEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ConstraintMemberJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.ConstraintRuleJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserRoleJpaRepository;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.RuleConflict;
import com.rbac2.unified.service.port.constraint.RuleSpec;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Holder;
import com.rbac2.unified.service.port.error.BusinessException.ConstraintMember;
import com.rbac2.unified.service.port.error.BusinessException.ConstraintViolation;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.structured.constraint.policy.ConstraintPolicy;
import com.rbac2.unified.service.structured.role.StructuredGrants;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** 整批授权按最终状态校验。用户角色变更只检查 UR，角色配置同时影响 UR 和 RP。 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class StructuredConstraints {
  private final ConstraintRuleJpaRepository ruleRepository;
  private final ConstraintMemberJpaRepository memberRepository;
  private final StructuredGrants grants;
  private final List<ConstraintPolicy> policies;

  private final UserJpaRepository users;
  private final UserRoleJpaRepository userRoles;
  private final ProtectedData protection;

  /** 用本批次变更后的直接角色覆盖原分配，再按有效角色检查 UR 规则。 */
  public void validateUserRoleChanges(Map<Long, Set<Long>> changes) {
    List<ConstraintRuleEntity> rules = ruleRepository.findByTargetTypeAndStatus(TargetType.UR, ResourceStatus.ACTIVE);
    if (rules.isEmpty()) {
      return;
    }
    Map<Long, Set<Long>> assignments = rules.stream().map(this::resolvePolicy).anyMatch(ConstraintPolicy::global)
        ? activeUserRoleAssignments() : new HashMap<>();
    assignments.putAll(changes);
    Map<Long, Set<Long>> effective = grants.effectiveRoles(assignments);
    Map<Long, Set<Long>> affected = new HashMap<>();
    changes.keySet().forEach(id -> affected.put(id, effective.get(id)));
    rejectViolations(evaluate(rules, effective, affected, null));
  }

  /** 角色变更会同时影响 RP 和 UR，一次返回两种关系下的违规规则。 */
  public void validateRoleChange() {
    List<ConstraintViolation> violations = new ArrayList<>(rolePermissionViolations(null));
    violations.addAll(userRoleViolations(null));
    rejectViolations(violations);
  }

  /** 权限配置或状态变更后检查角色配置和 RP 规则。 */
  public void validateRolePermissions() {
    rejectViolations(rolePermissionViolations(null));
  }

  /** 新增、修改或启用规则时检查存量授权，并筛选可见的冲突名单。 */
  void validateExistingAssignments(TargetType target, Function<Set<Long>, List<Holder>> visibleHolders) {
    rejectViolations(target == TargetType.UR
        ? userRoleViolations(visibleHolders) : rolePermissionViolations(visibleHolders));
  }

  /** 继承和菜单配置始终要合法。RP 基数只统计直接获权的角色。 */
  private List<ConstraintViolation> rolePermissionViolations(Function<Set<Long>, List<Holder>> visibleHolders) {
    Map<Long, Set<Long>> direct = grants.directPermissionsByRole();
    grants.validateRoleConfiguration(direct);
    List<ConstraintRuleEntity> rules = ruleRepository.findByTargetTypeAndStatus(TargetType.RP, ResourceStatus.ACTIVE);
    if (rules.isEmpty()) {
      return List.of();
    }
    Map<Long, Set<Long>> effective = rules.stream().map(this::resolvePolicy).allMatch(ConstraintPolicy::global)
        ? Map.of() : grants.effectivePermissionsByRole(direct);
    return evaluate(rules, direct, effective, visibleHolders);
  }

  /** UR 的基数、互斥和共现均按用户的有效角色集合计算。 */
  private List<ConstraintViolation> userRoleViolations(Function<Set<Long>, List<Holder>> visibleHolders) {
    List<ConstraintRuleEntity> rules = ruleRepository.findByTargetTypeAndStatus(TargetType.UR, ResourceStatus.ACTIVE);
    if (rules.isEmpty()) {
      return List.of();
    }
    Map<Long, Set<Long>> effective = grants.effectiveRoles(activeUserRoleAssignments());
    return evaluate(rules, effective, effective, visibleHolders);
  }

  /** 【GRASP 13.6 多态】按规则类型选择策略。基数策略统计全局持有量，互斥和共现策略逐个检查受影响对象的有效集合。 */
  private List<ConstraintViolation> evaluate(List<ConstraintRuleEntity> rules, Map<Long, Set<Long>> global,
      Map<Long, Set<Long>> affected, Function<Set<Long>, List<Holder>> visibleHolders) {
    List<Long> ruleIds = rules.stream().map(ConstraintRuleEntity::getId).toList();
    Map<Long, List<ConstraintMemberEntity>> members = memberRepository.findByRuleIdIn(ruleIds).stream()
        .collect(Collectors.groupingBy(ConstraintMemberEntity::getRuleId));
    Map<ConstraintRuleEntity, RuleConflict> failures = new LinkedHashMap<>();
    Set<Long> memberIds = new HashSet<>();
    for (ConstraintRuleEntity rule : rules) {
      ConstraintPolicy policy = resolvePolicy(rule);
      RuleConflict conflict = policy.violation(rule, members.get(rule.getId()), policy.global() ? global : affected);
      if (conflict != null) {
        failures.put(rule, conflict);
        memberIds.addAll(conflict.memberIds());
        if (conflict.dependentId() != null) {
          memberIds.add(conflict.dependentId());
        }
      }
    }
    if (failures.isEmpty()) {
      return List.of();
    }
    TargetType target = rules.getFirst().getTargetType();
    Map<Long, String> names = grants.constraintMemberNames(target, memberIds);
    Function<Long, ConstraintMember> member = id -> new ConstraintMember(id, names.get(id));
    List<ConstraintViolation> violations = new ArrayList<>();
    failures.forEach((rule, conflict) -> {
      ConstraintMember dependent = conflict.dependentId() == null ? null : member.apply(conflict.dependentId());
      List<ConstraintMember> involved = conflict.memberIds().stream().sorted().map(member).toList();
      List<Holder> holders = visibleHolders == null ? null : visibleHolders.apply(conflict.holderIds());
      violations.add(new ConstraintViolation(rule.getId(), rule.getName(), target, rule.getKind(),
          conflict.holderIds().size(), conflict.maxCount(), dependent, involved, holders));
    });
    return violations;
  }

  private void rejectViolations(List<ConstraintViolation> violations) {
    if (!violations.isEmpty()) {
      String message = violations.getFirst().visibleHolders() == null ? "授权违反约束" : "约束设置失败";
      throw BusinessException.constraintViolation(message, violations);
    }
  }

  /** 按传入的规则参数类型选择策略。 */
  ConstraintPolicy resolvePolicy(RuleSpec spec) {
    return policies.stream().filter(policy -> policy.type().isInstance(spec)).findFirst()
        .orElseThrow(() -> BusinessException.invalidInput("未注册的约束类型"));
  }

  /** 按已保存的规则类型选择策略。 */
  ConstraintPolicy resolvePolicy(ConstraintRuleEntity rule) {
    return policies.stream().filter(policy -> policy.kind().equals(rule.getKind())).findFirst()
        .orElseThrow(() -> BusinessException.invalidInput("未注册的约束类型"));
  }

  /** 校验用户信息及分配关系的签名，返回启用用户的直接角色。 */
  Map<Long, Set<Long>> activeUserRoleAssignments() {
    Map<Long, Set<Long>> direct = new HashMap<>();
    userRoles.findAll().forEach(link -> direct.computeIfAbsent(link.getUserId(), key -> new HashSet<>())
        .add(link.getRoleId()));
    Map<Long, Set<Long>> active = new HashMap<>();
    for (UserEntity user : users.findAll()) {
      protection.verify(user.getProfileMac(), protection.profile(user));
      Set<Long> roleIds = direct.getOrDefault(user.getId(), Set.of());
      protection.verify(user.getRoleSetMac(), protection.roles(user.getId(), roleIds));
      if (user.getStatus() == ResourceStatus.ACTIVE) {
        active.put(user.getId(), roleIds);
      }
    }
    return active;
  }
}
