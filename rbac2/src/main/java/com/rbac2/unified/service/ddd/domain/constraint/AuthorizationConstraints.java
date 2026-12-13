package com.rbac2.unified.service.ddd.domain.constraint;

import com.rbac2.unified.service.ddd.domain.constraint.AuthorizationRule.Relation;
import com.rbac2.unified.service.ddd.domain.permission.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.role.Role;
import com.rbac2.unified.service.ddd.domain.role.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.shared.DomainException;
import com.rbac2.unified.service.ddd.domain.user.User;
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

  /** 角色约束只允许业务角色，权限约束只允许已登记权限。 */
  public void validateConfiguration(AuthorizationRule rule, Snapshot state, List<AuthorizationRule> dependencies) {
    boolean valid = rule.relation() == Relation.USER_ROLE
        ? rule.referencedIds().stream().allMatch(state.hierarchy()::isBusinessRole)
        : rule.referencedIds().stream().allMatch(id -> state.catalog().get(id) != null);
    if (!valid) {
      throw new DomainException(DomainException.Reason.INVALID_REQUEST, "成员不存在或不适用于该约束关系。");
    }
    if (rule.dependency() != null && createsCycle(rule, dependencies)) {
      throw new DomainException(DomainException.Reason.INVALID_REQUEST, "共现约束不能形成循环依赖。");
    }
  }

  /** 用新配置替换原规则后检查同一关系下的依赖图。 */
  public boolean createsCycle(AuthorizationRule candidate, List<AuthorizationRule> configured) {
    return candidate.dependency().createsCycle(configured.stream()
        .filter(rule -> !Objects.equals(rule.id(), candidate.id())).map(AuthorizationRule::dependency).toList());
  }

  /** 返回当前规则的所有冲突，单纯授权变更时无需再次检查角色继承组合。 */
  public List<Violation> evaluate(AuthorizationRule rule, Snapshot snapshot, boolean assignmentsOnly) {
    boolean userRule = rule.relation() == Relation.USER_ROLE;
    if (rule.type().countsHolders()) {
      List<Subject> holders = holders(rule, snapshot);
      return holders.size() > rule.limit()
          ? List.of(new Violation(rule, holders, userRule, null, null, holders.size())) : List.of();
    }
    List<Violation> conflicts = new ArrayList<>();
    if (userRule) {
      snapshot.users().forEach(user -> checkGroup(rule, user.effectiveBusinessRoleIds(snapshot.hierarchy()),
          userSubject(user), true, conflicts));
      if (assignmentsOnly || !rule.type().checksRoleHierarchy()) {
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
    long member = rule.memberIds().getFirst();
    if (rule.relation() == Relation.USER_ROLE) {
      return snapshot.users().stream().filter(user -> user.effectiveBusinessRoleIds(snapshot.hierarchy()).contains(member))
          .map(AuthorizationConstraints::userSubject).sorted(Comparator.comparingLong(Subject::id)).toList();
    }
    return snapshot.roles().stream().filter(role -> role.getDirectPermissionIds().contains(member))
        .map(AuthorizationConstraints::roleSubject).sorted(Comparator.comparingLong(Subject::id)).toList();
  }

  private void checkGroup(AuthorizationRule rule, Collection<Long> effective, Subject subject,
      boolean userSubject, List<Violation> conflicts) {
    if (rule.dependency() != null) {
      List<Long> missing = rule.dependency().missingFrom(effective);
      if (!missing.isEmpty()) {
        conflicts.add(new Violation(rule, List.of(subject), userSubject, null, missing, null));
      }
      return;
    }
    List<Long> present = rule.memberIds().stream().filter(effective::contains).toList();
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
