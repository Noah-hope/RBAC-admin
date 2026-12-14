package com.rbac2.unified.service.ddd.domain.model;

import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule.Relation;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** 根据同一授权快照判断跨聚合规则，避免分配、审批和状态更新各自解释约束。 */
public final class AuthorizationConstraints {
  /** 跨聚合计算所需的角色、用户和权限快照。 */
  public record Snapshot(List<Role> roles, RoleHierarchy hierarchy, List<User> users, PermissionCatalog catalog) {}

  /** 违反约束的主体。部门信息用于按管理范围过滤。 */
  public record Subject(long id, String name, Long departmentId) {}

  /** 某条规则未满足时的事实和参与主体。 */
  public record Violation(AuthorizationRule rule, List<Subject> subjects, boolean userSubjects,
                          List<Long> present, List<Long> missing, Integer actual) {}

  /** 保留冲突事实，并单独列出管理范围内可展示的主体和省略数量。 */
  public record ScopedViolation(Violation violation, List<Subject> visibleSubjects, int omittedCount) {}

  /** 角色约束只允许业务角色，权限约束只允许已登记权限。 */
  public void validateConfiguration(AuthorizationRule rule, Snapshot state, List<AuthorizationRule> dependencies) {
    boolean valid = rule.getRelation() == Relation.USER_ROLE
        ? rule.referencedIds().stream().allMatch(state.hierarchy()::isBusinessRole)
        : rule.referencedIds().stream().allMatch(id -> state.catalog().get(id) != null);
    if (!valid) {
      throw new ManagementFailure(ManagementFailure.Reason.INVALID_REQUEST, "成员不存在或不适用于该约束关系。");
    }
    if (rule.getDependency() != null && createsCycle(rule, dependencies)) {
      throw new ManagementFailure(ManagementFailure.Reason.INVALID_REQUEST, "共现约束不能形成循环依赖。");
    }
  }

  /** 用新配置替换原规则后检查同一关系下的依赖图。 */
  public boolean createsCycle(AuthorizationRule candidate, List<AuthorizationRule> configured) {
    return candidate.getDependency().createsCycle(configured.stream()
        .filter(rule -> !Objects.equals(rule.getId(), candidate.getId())).map(AuthorizationRule::getDependency).toList());
  }

  /** 保存或启用规则时，总管理员可查看全部冲突主体。 */
  public List<ScopedViolation> evaluateEnabled(AuthorizationRule rule, Snapshot snapshot) {
    if (rule.getStatus() != ResourceStatus.ACTIVE) {
      return List.of();
    }
    return evaluateVisible(List.of(rule), snapshot, false, null);
  }

  /** 在加载授权快照前判断本次变更是否涉及任何规则。 */
  public boolean hasApplicableRules(List<AuthorizationRule> rules, boolean assignmentsOnly) {
    return rules.stream().anyMatch(rule -> applies(rule, assignmentsOnly));
  }

  /** 仅变更用户角色分配时，角色与权限的关联不受影响。 */
  private boolean applies(AuthorizationRule rule, boolean assignmentsOnly) {
    return !assignmentsOnly || rule.getRelation() == Relation.USER_ROLE;
  }

  /** 只裁剪用户主体，部门范围为空集时仍保留冲突，范围为 null 时全部可见。 */
  public List<ScopedViolation> evaluateVisible(List<AuthorizationRule> rules, Snapshot snapshot,
      boolean assignmentsOnly, Set<Long> scope) {
    return rules.stream()
        .filter(rule -> applies(rule, assignmentsOnly))
        .flatMap(rule -> evaluate(rule, snapshot, assignmentsOnly).stream())
        .map(violation -> restrictToScope(violation, scope))
        .toList();
  }

  /** 角色主体不属于部门，无部门的用户仅总管理员可见。 */
  private ScopedViolation restrictToScope(Violation violation, Set<Long> scope) {
    List<Subject> subjects = violation.subjects();
    if (scope == null || !violation.userSubjects()) {
      return new ScopedViolation(violation, subjects, 0);
    }
    List<Subject> visible = subjects.stream()
        .filter(subject -> subject.departmentId() != null && scope.contains(subject.departmentId()))
        .toList();
    return new ScopedViolation(violation, visible, subjects.size() - visible.size());
  }

  /** 返回当前规则的所有冲突，单纯授权变更时无需再次检查角色继承组合。 */
  public List<Violation> evaluate(AuthorizationRule rule, Snapshot snapshot, boolean assignmentsOnly) {
    boolean userRule = rule.getRelation() == Relation.USER_ROLE;
    if (rule.getType().countsHolders()) {
      List<Subject> holders = holders(rule, snapshot);
      return holders.size() > rule.getLimit()
          ? List.of(new Violation(rule, holders, userRule, null, null, holders.size())) : List.of();
    }
    List<Violation> conflicts = new ArrayList<>();
    if (userRule) {
      snapshot.users().forEach(user -> checkGroup(rule, user.effectiveBusinessRoleIds(snapshot.hierarchy()),
          userSubject(user), true, conflicts));
      if (assignmentsOnly || !rule.getType().checksRoleHierarchy()) {
        return conflicts;
      }
    }
    for (Role role : snapshot.roles()) {
      if (!role.isBusiness()) {
        continue;
      }
      Set<Long> effective = userRule ? snapshot.hierarchy().ancestorsIncluding(List.of(role.getId()))
          : snapshot.catalog().activeIds(snapshot.hierarchy().effectivePermissionIds(role.getId()));
      checkGroup(rule, effective, roleSubject(role), false, conflicts);
    }
    return conflicts;
  }

  /** 用户按有效角色去重，权限配置名额只按直接关联统计。 */
  public List<Subject> holders(AuthorizationRule rule, Snapshot snapshot) {
    long member = rule.getMemberIds().getFirst();
    if (rule.getRelation() == Relation.USER_ROLE) {
      return snapshot.users().stream().filter(user -> user.effectiveBusinessRoleIds(snapshot.hierarchy()).contains(member))
          .map(AuthorizationConstraints::userSubject).sorted(Comparator.comparingLong(Subject::id)).toList();
    }
    return snapshot.roles().stream().filter(role -> role.getDirectPermissionIds().contains(member))
        .map(AuthorizationConstraints::roleSubject).sorted(Comparator.comparingLong(Subject::id)).toList();
  }

  /** 按主体检查组内互斥和共现条件。 */
  private void checkGroup(AuthorizationRule rule, Collection<Long> effective, Subject subject,
      boolean userSubject, List<Violation> conflicts) {
    if (rule.getDependency() != null) {
      List<Long> missing = rule.getDependency().missingFrom(effective);
      if (!missing.isEmpty()) {
        conflicts.add(new Violation(rule, List.of(subject), userSubject, null, missing, null));
      }
      return;
    }
    List<Long> present = rule.getMemberIds().stream().filter(effective::contains).toList();
    if (present.size() > 1) {
      conflicts.add(new Violation(rule, List.of(subject), userSubject, present, null, null));
    }
  }

  private static Subject userSubject(User user) {
    return new Subject(user.getId(), user.getName(), user.getDepartmentId());
  }

  private static Subject roleSubject(Role role) {
    return new Subject(role.getId(), role.getName(), null);
  }
}
