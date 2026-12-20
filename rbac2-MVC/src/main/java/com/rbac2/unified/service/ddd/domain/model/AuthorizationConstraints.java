package com.rbac2.unified.service.ddd.domain.model;

import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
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

  /** UR 规则引用的角色必须全部存在，停用规则也要检查。 */
  public void requireValidMembers(AuthorizationRule rule, RoleHierarchy hierarchy) {
    rule.getMembers().forEach(member -> hierarchy.require(member.id()));
  }

  /** RP 规则引用的权限必须全部存在，停用规则也要检查。 */
  public void requireValidMembers(AuthorizationRule rule, PermissionCatalog permissions) {
    rule.getMembers().forEach(member -> permissions.require(member.id()));
  }

  /** 只计算当前关系下的启用规则。 */
  public List<BusinessException.ConstraintViolation> validateAuthorization(List<AuthorizationRule> rules, TargetType type,
      Map<Long, Set<Long>> effective, Map<Long, Set<Long>> direct) {
    return rules.stream().filter(rule -> rule.appliesTo(type))
        .flatMap(rule -> policy(rule).evaluate(rule, effective, direct).stream()
            .map(reason -> new BusinessException.ConstraintViolation(rule.getId(), rule.getName(), reason))).toList();
  }

  /** 用整批变更后的快照计算持有关系。角色权限基数只统计直接配置。 */
  public void requireValid(List<AuthorizationRule> rules, Collection<User> users,
      Collection<Role> roles, PermissionCatalog permissions) {
    validateConfiguration(rules);
    RoleHierarchy hierarchy = new RoleHierarchy(roles);
    hierarchy.validateMenus(permissions);
    Map<Long, Set<Long>> directPermissions = directPermissionsByRole(roles);
    Map<Long, Set<Long>> effectivePermissions = new HashMap<>();
    for (Role role : roles) {
      Long id = role.getId();
      effectivePermissions.put(id, hierarchy.effectivePermissions(Set.of(id), permissions));
    }
    for (AuthorizationRule rule : rules) {
      if (rule.getTargetType() == TargetType.UR) {
        requireValidMembers(rule, hierarchy);
      } else {
        requireValidMembers(rule, permissions);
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

  /** 查询基数规则的全部持有人，管理范围只影响展示明细。 */
  public Set<Long> cardinalityHolders(AuthorizationRule rule, Collection<User> users, Collection<Role> roles) {
    if (rule.getTargetType() == TargetType.RP) {
      return CardinalityPolicy.holderIds(rule, Map.of(), directPermissionsByRole(roles));
    }
    return CardinalityPolicy.holderIds(rule, effectiveRolesByUser(users, new RoleHierarchy(roles)), Map.of());
  }

  /** UR 基数明细仅展示管理者所在部门及其下级部门的持有人。 */
  public List<User> visibleUserHolders(Set<Long> holderIds, Collection<User> users,
      DepartmentTree tree, Long managerDepartmentId) {
    Set<Long> scope = tree.subtreeOf(managerDepartmentId);
    return users.stream()
        .filter(user -> holderIds.contains(user.getId()))
        .filter(user -> scope.contains(user.getDepartmentId()))
        .toList();
  }

  /** 角色停用仍保留直接配置的权限。 */
  private Map<Long, Set<Long>> directPermissionsByRole(Collection<Role> roles) {
    return roles.stream().collect(Collectors.toMap(Role::getId, Role::getPermissionIds));
  }

  /** 仅启用用户持有有效角色，直接角色与继承角色合并去重。 */
  private Map<Long, Set<Long>> effectiveRolesByUser(Collection<User> users, RoleHierarchy hierarchy) {
    Map<Long, Set<Long>> effectiveRoles = new HashMap<>();
    for (User user : users) {
      effectiveRoles.put(user.getId(), user.isActive() ? hierarchy.effectiveRoles(user.getRoleIds()) : Set.of());
    }
    return effectiveRoles;
  }

  /** 将用户的直接和有效角色交给各条 UR 规则校验。 */
  private List<BusinessException.ConstraintViolation> userRoleViolations(List<AuthorizationRule> rules,
      Collection<User> users, RoleHierarchy hierarchy) {
    Map<Long, Set<Long>> directRoles = users.stream().collect(Collectors.toMap(User::getId, User::getRoleIds));
    return validateAuthorization(rules, TargetType.UR, effectiveRolesByUser(users, hierarchy), directRoles);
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
