package com.rbac2.unified.service.ddd.application.constraint;

import com.rbac2.unified.service.ddd.application.auth.Operator;
import com.rbac2.unified.service.ddd.application.constraint.RuleConflict.VisibleViolation;
import com.rbac2.unified.service.ddd.application.shared.OperationRecorder;
import com.rbac2.unified.service.ddd.application.shared.OperationTarget;
import com.rbac2.unified.service.ddd.domain.app.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.app.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.constraint.AuthorizationConstraints.Snapshot;
import com.rbac2.unified.service.ddd.domain.constraint.AuthorizationConstraints.Subject;
import com.rbac2.unified.service.ddd.domain.constraint.AuthorizationConstraints.Violation;
import com.rbac2.unified.service.ddd.domain.constraint.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.constraint.AuthorizationRule.Relation;
import com.rbac2.unified.service.ddd.domain.constraint.AuthorizationRule.Type;
import com.rbac2.unified.service.ddd.domain.constraint.AuthorizationRule;
import com.rbac2.unified.service.ddd.domain.constraint.AuthorizationRuleRepository;
import com.rbac2.unified.service.ddd.domain.department.DepartmentRepository;
import com.rbac2.unified.service.ddd.domain.permission.Permission;
import com.rbac2.unified.service.ddd.domain.permission.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.permission.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.role.Role;
import com.rbac2.unified.service.ddd.domain.role.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.role.RoleRepository;
import com.rbac2.unified.service.ddd.domain.shared.DomainException;
import com.rbac2.unified.service.ddd.domain.shared.DomainPage;
import com.rbac2.unified.service.ddd.domain.shared.ResourceStatus;
import com.rbac2.unified.service.ddd.domain.user.UserRepository;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 管理约束聚合，并在授权事务内将当前快照交给领域服务校验。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class ConstraintApplicationService {
  private final AuthorizationRuleRepository rules;
  private final RoleRepository roles;
  private final UserRepository users;
  private final PermissionRepository permissions;
  private final DepartmentRepository departments;
  private final BusinessApplicationRepository applications;
  private final OperationRecorder recorder;
  private final AuthorizationConstraints policy = new AuthorizationConstraints();

  /** 带显示名称的规则成员。 */
  public record Member(long id, String name, Long applicationId, String applicationName) {}

  /** 单条规则及其持有人页。 */
  public record Details(AuthorizationRule rule, List<Member> members, DomainPage<Subject> holders,
                        Member dependentMember, List<Member> prerequisiteMembers) {}

  /** 管理配置的分页查询。 */
  @Transactional(readOnly = true)
  public DomainPage<Details> list(Operator actor, Type type, Relation relation, ResourceStatus status,
      int page, int pageSize) {
    actor.requireTotalAdmin();
    DomainPage<AuthorizationRule> found = rules.search(type, relation, status, page, pageSize);
    boolean describeDirection = found.items().stream().anyMatch(rule -> rule.dependency() != null);
    RoleHierarchy hierarchy = describeDirection ? RoleHierarchy.of(roles.findAll()) : null;
    PermissionCatalog catalog = describeDirection ? permissions.loadCatalog() : null;
    return new DomainPage<>(found.items().stream().map(rule -> describe(rule, null, null, hierarchy, catalog))
        .toList(), found.total());
  }

  /** 查询成员和当前名额占用。 */
  @Transactional(readOnly = true)
  public Details get(Operator actor, long id, int page, int pageSize) {
    actor.requireTotalAdmin();
    return details(require(id), snapshot(), page, pageSize);
  }

  /** 根据当前授权关系验证新配置，再保存。 */
  @Transactional
  public Details save(Operator actor, AuthorizationRule rule) {
    actor.requireTotalAdmin();
    lockChanges();
    if (rule.id() != null && require(rule.id()).type() != rule.type()) {
      throw new DomainException(DomainException.Reason.INVALID_REQUEST, "约束类型不能修改。");
    }
    Snapshot state = snapshot();
    if (!validMembers(rule, state)) {
      throw new DomainException(DomainException.Reason.INVALID_REQUEST, "成员不存在或不适用于该约束关系。");
    }
    if (rule.dependency() != null && policy.createsCycle(rule, rules.findCooccurrences(rule.relation()))) {
      throw new DomainException(DomainException.Reason.INVALID_REQUEST, "共现约束不能形成循环依赖。");
    }
    verifyEnabled(rule, state);
    AuthorizationRule saved = rules.save(rule);
    record(actor, saved, rule.id() == null ? "新增约束" : "编辑约束");
    return details(saved, state, 1, 20);
  }

  /** 启用前验证历史配置。 */
  @Transactional
  public Details changeStatus(Operator actor, long id, ResourceStatus status) {
    actor.requireTotalAdmin();
    lockChanges();
    AuthorizationRule rule = require(id).withStatus(status);
    Snapshot state = snapshot();
    verifyEnabled(rule, state);
    record(actor, rules.save(rule), "修改约束状态");
    return details(rule, state, 1, 20);
  }

  /** 删除授权约束配置。 */
  @Transactional
  public void delete(Operator actor, long id) {
    actor.requireTotalAdmin();
    lockChanges();
    AuthorizationRule rule = require(id);
    rules.delete(rule);
    record(actor, rule, "删除约束");
  }

  /** 与结构化实现共用数据库写锁，防止并发占用同一名额。 */
  public void lockChanges() {
    rules.lockChanges();
  }

  /** 使用事务中的授权结果检查所有受影响规则。 */
  public void validate(Operator actor, boolean assignmentsOnly) {
    List<AuthorizationRule> active = rules.findActive().stream()
        .filter(rule -> !assignmentsOnly || rule.relation() == Relation.USER_ROLE).toList();
    if (active.isEmpty()) {
      return;
    }
    Snapshot state = snapshot();
    Set<Long> scope = actor.isTotalAdmin() ? null : actor.manageableDepartments(departments.loadTree(), null);
    reject(active.stream().flatMap(rule -> policy.evaluate(rule, state, assignmentsOnly).stream()).toList(), scope);
  }

  private void verifyEnabled(AuthorizationRule rule, Snapshot state) {
    if (rule.status() == ResourceStatus.ACTIVE) {
      reject(policy.evaluate(rule, state, false), null);
    }
  }

  private void reject(List<Violation> failures, Set<Long> scope) {
    if (!failures.isEmpty()) {
      throw new RuleConflict(failures.stream().map(failure -> {
        List<Subject> visible = scope == null || !failure.userSubjects() ? failure.subjects()
            : failure.subjects().stream().filter(subject -> subject.departmentId() != null
                && scope.contains(subject.departmentId())).toList();
        return new VisibleViolation(new Violation(failure.rule(), visible, failure.userSubjects(),
            failure.present(), failure.missing(), failure.actual()), failure.subjects().size() - visible.size());
      }).toList());
    }
  }

  private boolean validMembers(AuthorizationRule rule, Snapshot state) {
    return rule.relation() == Relation.USER_ROLE
        ? rule.referencedIds().stream().allMatch(state.hierarchy()::isBusinessRole)
        : rule.referencedIds().stream().allMatch(id -> state.catalog().get(id) != null);
  }

  private Details details(AuthorizationRule rule, Snapshot state, int page, int pageSize) {
    List<Member> entries = rule.dependency() == null ? rule.memberIds().stream()
        .map(id -> describeMember(rule.relation(), id, state.hierarchy(), state.catalog())).toList() : null;
    DomainPage<Subject> holders = null;
    if (rule.type().countsHolders()) {
      List<Subject> all = policy.holders(rule, state);
      holders = new DomainPage<>(all.stream().skip((long) (page - 1) * pageSize).limit(pageSize).toList(), all.size());
    }
    return describe(rule, entries, holders, state.hierarchy(), state.catalog());
  }

  /** 共现的列表和详情使用相同的方向字段。 */
  private Details describe(AuthorizationRule rule, List<Member> ordinary, DomainPage<Subject> holders,
                           RoleHierarchy hierarchy, PermissionCatalog catalog) {
    if (rule.dependency() == null) {
      return new Details(rule, ordinary, holders, null, null);
    }
    Member dependent = describeMember(rule.relation(), rule.dependency().dependentMemberId(), hierarchy, catalog);
    List<Member> prerequisites = rule.dependency().prerequisiteMemberIds().stream()
        .map(id -> describeMember(rule.relation(), id, hierarchy, catalog)).toList();
    return new Details(rule, ordinary, holders, dependent, prerequisites);
  }

  /** 将角色名称或带应用信息的权限名称填入可读结果。 */
  private Member describeMember(Relation relation, long id, RoleHierarchy hierarchy, PermissionCatalog catalog) {
    if (relation == Relation.USER_ROLE) {
      return new Member(id, hierarchy.nameOf(id), null, null);
    }
    Permission permission = catalog.get(id);
    BusinessApplication application = applications.findById(permission.applicationId()).orElseThrow();
    return new Member(id, permission.name(), application.getId(), application.getName());
  }

  private AuthorizationRule require(long id) {
    return rules.findById(id).orElseThrow(() ->
        new DomainException(DomainException.Reason.NOT_FOUND, "约束规则不存在。"));
  }

  private Snapshot snapshot() {
    List<Role> currentRoles = roles.findAll();
    return new Snapshot(currentRoles, RoleHierarchy.of(currentRoles), users.findAll(), permissions.loadCatalog());
  }

  private void record(Operator actor, AuthorizationRule rule, String action) {
    recorder.recordGlobal(actor, action, rule.name(), new OperationTarget("CONSTRAINT", rule.id(), rule.name(), null));
  }
}
