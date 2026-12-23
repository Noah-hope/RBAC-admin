package com.rbac2.unified.service.ddd.domain.model;

import com.rbac2.unified.service.port.constraint.RuleConflict;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Holder;
import com.rbac2.unified.service.port.error.BusinessException.ConstraintMember;
import com.rbac2.unified.service.port.error.BusinessException.ConstraintViolation;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 【GRASP 13.6 多态】按规则类型选择策略校验配置。检查整批授权时，统一调用各策略的 {@code evaluate} 并汇总违规项。 */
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

  /** 仅在设置规则且发生冲突时查询可见名单。普通授权只需要成员名称和原因。 */
  public List<ConstraintViolation> validateAuthorization(List<AuthorizationRule> rules, TargetType type,
      Map<Long, Set<Long>> effective, Map<Long, Set<Long>> direct, Function<Long, String> memberName,
      Function<Set<Long>, List<Holder>> visibleHolders) {
    Function<Long, ConstraintMember> member = id -> new ConstraintMember(id, memberName.apply(id));
    List<ConstraintViolation> violations = new ArrayList<>();
    for (AuthorizationRule rule : rules) {
      if (!rule.appliesTo(type)) {
        continue;
      }
      for (RuleConflict conflict : policy(rule).evaluate(rule, effective, direct)) {
        ConstraintMember dependent = conflict.dependentId() == null ? null : member.apply(conflict.dependentId());
        List<ConstraintMember> members = conflict.memberIds().stream().sorted().map(member).toList();
        List<Holder> holders = visibleHolders == null ? null : visibleHolders.apply(conflict.holderIds());
        violations.add(new ConstraintViolation(rule.getId(), rule.getName(), type, rule.getKind(),
            conflict.holderIds().size(), conflict.maxCount(), dependent, members, holders));
      }
    }
    return violations;
  }

  /** 用整批变更后的快照计算持有关系。角色权限基数只统计直接配置。 */
  public void requireValid(List<AuthorizationRule> rules, Collection<User> users,
      Collection<Role> roles, PermissionCatalog permissions) {
    requireValid(rules, users, roles, permissions, null);
  }

  /** 设置 RP 规则时，列出所有与规则冲突的角色。 */
  public void checkRoleRule(AuthorizationRule rule, Collection<Role> roles, PermissionCatalog permissions) {
    requireValid(List.of(rule), List.of(), roles, permissions, ids -> roleHolders(ids, roles));
  }

  /** 设置 UR 规则时，根据管理员的可见范围列出冲突用户。 */
  public void checkUserRule(AuthorizationRule rule, Collection<User> users, RoleHierarchy hierarchy,
      Function<Set<Long>, List<Holder>> visibleHolders) {
    rejectViolations(userRoleViolations(List.of(rule), users, hierarchy, visibleHolders));
  }

  private void requireValid(List<AuthorizationRule> rules, Collection<User> users,
      Collection<Role> roles, PermissionCatalog permissions, Function<Set<Long>, List<Holder>> roleHolders) {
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
    List<ConstraintViolation> errors = new ArrayList<>(
        userRoleViolations(rules, users, hierarchy, null));
    errors.addAll(validateAuthorization(rules, TargetType.RP, effectivePermissions, directPermissions,
        id -> permissions.require(id).getName(), roleHolders));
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
    rejectViolations(userRoleViolations(rules, users, hierarchy, null));
  }

  /** 查询基数规则的全部持有人，管理范围只影响展示明细。 */
  public Set<Long> cardinalityHolders(AuthorizationRule rule, Collection<User> users, Collection<Role> roles) {
    if (rule.getTargetType() == TargetType.RP) {
      return CardinalityPolicy.holderIds(rule, Map.of(), directPermissionsByRole(roles));
    }
    return CardinalityPolicy.holderIds(rule, effectiveRolesByUser(users, new RoleHierarchy(roles)), Map.of());
  }

  /** RP 规则的基数明细和冲突名单都展示持有角色。 */
  public List<Holder> roleHolders(Set<Long> ids, Collection<Role> roles) {
    return roles.stream().filter(role -> ids.contains(role.getId()))
        .map(role -> new Holder(role.getId(), role.getName())).toList();
  }

  /** UR 基数明细和冲突名单仅展示管理者所在部门及其下级部门的持有人。 */
  public List<Holder> visibleUserHolders(Set<Long> holderIds, Collection<User> users,
      DepartmentTree tree, Long managerDepartmentId) {
    Set<Long> scope = tree.subtreeOf(managerDepartmentId);
    return users.stream()
        .filter(user -> holderIds.contains(user.getId()))
        .filter(user -> scope.contains(user.getDepartmentId()))
        .map(user -> new Holder(user.getId(), user.getName())).toList();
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
  private List<ConstraintViolation> userRoleViolations(List<AuthorizationRule> rules,
      Collection<User> users, RoleHierarchy hierarchy, Function<Set<Long>, List<Holder>> visibleHolders) {
    Map<Long, Set<Long>> directRoles = users.stream().collect(Collectors.toMap(User::getId, User::getRoleIds));
    return validateAuthorization(rules, TargetType.UR, effectiveRolesByUser(users, hierarchy), directRoles,
        id -> hierarchy.require(id).getName(), visibleHolders);
  }

  private void rejectViolations(List<ConstraintViolation> errors) {
    if (!errors.isEmpty()) {
      String message = errors.getFirst().visibleHolders() == null ? "授权违反约束" : "约束设置失败";
      throw BusinessException.constraintViolation(message, errors);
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
