package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 校验最终配置和批量授权结果。 */
public final class AuthorizationConstraints {
  private final Map<String, ConstraintPolicy> policies;

  /** 按规则标识索引外部装配的约束策略。 */
  public AuthorizationConstraints(Collection<ConstraintPolicy> policies) {
    this.policies = policies.stream().collect(Collectors.toUnmodifiableMap(ConstraintPolicy::kind, p -> p));
  }

  /** 校验候选配置，传入替换旧版本后的规则列表。 */
  public void validateConfiguration(List<AuthorizationRule> rules) {
    rules.forEach(rule -> policy(rule).validateConfiguration(rule, rules));
  }

  /** 只计算当前关系下的启用规则。 */
  public List<BusinessException.ConstraintViolation> validateAuthorization(List<AuthorizationRule> rules, TargetType type,
      Map<Long, Set<Long>> effective, Map<Long, Set<Long>> direct) {
    return rules.stream().filter(rule -> rule.isActive() && rule.getTargetType() == type)
        .flatMap(rule -> policy(rule).evaluate(rule, effective, direct).stream()
            .map(reason -> new BusinessException.ConstraintViolation(rule.getId(), rule.getName(), reason))).toList();
  }

  /** 用整批变更后的快照计算持有关系。角色权限基数只统计直接配置。 */
  public void requireValid(List<AuthorizationRule> rules, Collection<User> users,
      Collection<Role> roles, PermissionCatalog permissions) {
    validateConfiguration(rules);
    RoleHierarchy hierarchy = new RoleHierarchy(roles);
    hierarchy.validateMenus(permissions);
    Set<Long> knownRoles = new HashSet<>();
    Map<Long, Set<Long>> directPermissions = new HashMap<>();
    Map<Long, Set<Long>> effectivePermissions = new HashMap<>();
    for (Role role : roles) {
      Long id = role.getId();
      knownRoles.add(id);
      directPermissions.put(id, role.getPermissionIds());
      effectivePermissions.put(id, hierarchy.effectivePermissions(Set.of(id), permissions));
    }
    for (AuthorizationRule rule : rules) {
      for (AuthorizationRule.Member member : rule.getMembers()) {
        if (rule.getTargetType() == TargetType.RP) {
          permissions.require(member.id());
        } else if (!knownRoles.contains(member.id())) {
          throw BusinessException.notFound("约束引用的角色不存在");
        }
      }
    }
    List<BusinessException.ConstraintViolation> errors = new ArrayList<>(
        userRoleViolations(rules, users, hierarchy));
    errors.addAll(validateAuthorization(rules, TargetType.RP, effectivePermissions, directPermissions));
    rejectViolations(errors);
  }

  /** 应用或权限变化时，仅校验角色权限约束及菜单完整性。 */
  public void requireValidRolePermissions(List<AuthorizationRule> rules, Collection<Role> roles,
      PermissionCatalog permissions) {
    List<AuthorizationRule> relevant = rules.stream()
        .filter(rule -> rule.getTargetType() == TargetType.RP).toList();
    requireValid(relevant, List.of(), roles, permissions);
  }

  /** 用户变更只影响用户与角色的关系，不触发角色权限配置校验。 */
  public void requireValidUserRoles(List<AuthorizationRule> rules, Collection<User> users, RoleHierarchy hierarchy) {
    rejectViolations(userRoleViolations(rules, users, hierarchy));
  }

  private List<BusinessException.ConstraintViolation> userRoleViolations(List<AuthorizationRule> rules,
      Collection<User> users, RoleHierarchy hierarchy) {
    Map<Long, Set<Long>> effectiveRoles = new HashMap<>();
    Map<Long, Set<Long>> directRoles = new HashMap<>();
    for (User user : users) {
      directRoles.put(user.getId(), user.getRoleIds());
      effectiveRoles.put(user.getId(), user.isActive() ? hierarchy.effectiveRoles(user.getRoleIds()) : Set.of());
    }
    return validateAuthorization(rules, TargetType.UR, effectiveRoles, directRoles);
  }

  private void rejectViolations(List<BusinessException.ConstraintViolation> errors) {
    if (!errors.isEmpty()) {
      throw BusinessException.constraintViolation("授权违反约束", errors);
    }
  }

  private ConstraintPolicy policy(AuthorizationRule rule) {
    ConstraintPolicy policy = policies.get(rule.getKind());
    if (policy == null) {
      throw BusinessException.invalidInput("未注册的约束类型");
    }
    return policy;
  }
}
