package com.rbac2.unified.service.structured.constraint;

import static com.rbac2.unified.infrastructure.persistence.entity.UserAccount.ACTIVE;
import static com.rbac2.unified.service.port.constraint.type.ConstraintType.Relation.ROLE_PERMISSION;
import static com.rbac2.unified.service.port.constraint.type.ConstraintType.Relation.USER_ROLE;
import static com.rbac2.unified.service.port.constraint.type.ConstraintType.Type.CO_OCCURRENCE;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.infrastructure.persistence.ConstraintMemberStore.Selection;
import com.rbac2.unified.infrastructure.persistence.ConstraintMemberStore;
import com.rbac2.unified.infrastructure.persistence.JpaAuthorizationGraph.Graph;
import com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintRule;
import com.rbac2.unified.infrastructure.persistence.entity.Department;
import com.rbac2.unified.infrastructure.persistence.entity.Permission;
import com.rbac2.unified.infrastructure.persistence.entity.Role;
import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.entity.UserRole;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ConstraintRuleMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.service.port.auth.gateway.ProfileProtection;
import com.rbac2.unified.service.port.auth.gateway.UserRoleIntegrity;
import com.rbac2.unified.service.port.constraint.ConstraintFailure;
import com.rbac2.unified.service.port.constraint.ConstraintUseCase;
import com.rbac2.unified.service.port.constraint.command.SaveConstraintCommand;
import com.rbac2.unified.service.port.constraint.query.GetConstraintQuery;
import com.rbac2.unified.service.port.constraint.query.ListConstraintsQuery;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Member;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Subject;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Summary;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Usage;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Violation;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;
import com.rbac2.unified.service.port.constraint.type.ConstraintType.Relation;
import com.rbac2.unified.service.port.constraint.type.ConstraintType.Type;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.Cooccurrence;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import com.rbac2.unified.service.structured.audit.StructuredOperationLogService;
import com.rbac2.unified.service.structured.department.StructuredDepartmentService;
import com.rbac2.unified.service.structured.permission.StructuredRolePermissionService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 维护约束规则，并在已有业务事务中检查拟保存后的授权关系。 */
@Service
@Profile("structured")
@Qualifier("baseConstraintUseCase")
@RequiredArgsConstructor
public class StructuredConstraintService implements ConstraintUseCase {

  private static final String TARGET = "CONSTRAINT";

  private final ProfileProtection<UserAccount> protection;
  private final UserRoleIntegrity<UserAccount> integrity;
  private final ApplicationMapper applications;
  private final ConstraintRuleMapper rules;
  private final ConstraintMemberStore members;
  private final StructuredRolePermissionService permissions;
  private final UserMapper users;
  private final UserRoleMapper assignments;
  private final StructuredDepartmentService departments;
  private final StructuredOperationLogService logs;

  /** 总管理员分页查看规则。 */
  @Transactional(readOnly = true)
  public PageResult<Summary> list(SessionUser actor, ListConstraintsQuery query) {
    Type type = query.type();
    Relation relation = query.relation();
    String status = query.status();
    int page = query.page();
    int pageSize = query.pageSize();
    actor.requireTotalAdmin();
    Page<ConstraintRule> result = rules.search(type, relation, status, PageRequest.of(page - 1, pageSize));
    List<Long> directionalIds = result.stream().filter(rule -> rule.getType() == CO_OCCURRENCE)
        .map(ConstraintRule::getId).toList();
    Map<Long, Selection> selections = members.getAll(directionalIds);
    Graph graph = directionalIds.isEmpty() ? null : permissions.load();
    List<Summary> summaries = result.stream().map(rule -> {
      Selection selection = selections.get(rule.getId());
      Cooccurrence dependency = selection == null ? null : selection.dependency();
      return new Summary(rule.getId(), rule.getName(), rule.getType(), rule.getRelation(), rule.getStatus(),
          dependentMember(rule, dependency, graph), prerequisiteMembers(rule, dependency, graph));
    }).toList();
    return new PageResult<>(summaries, page, pageSize, result.getTotalElements());
  }

  /** 返回成员名称与按当前关系计算的使用量。 */
  @Transactional(readOnly = true)
  public ConstraintResult get(SessionUser actor, GetConstraintQuery query) {
    long id = query.id();
    int page = query.page();
    int pageSize = query.pageSize();
    actor.requireTotalAdmin();
    ConstraintRule rule = require(id);
    return detail(rule, members.get(id), snapshot(), page, pageSize);
  }

  /** 在读取待变更关系前锁定权限中心，防止两个事务同时使用同一约束名额。 */
  @Transactional(propagation = Propagation.MANDATORY)
  public void lockForChange() {
    applications.findByCodeForUpdate(BusinessApplication.PERMISSION_CENTER).orElseThrow();
  }

  /** 校验拟启用规则后保存新增或编辑。 */
  @Transactional
  public ConstraintResult save(SessionUser actor, Long id, SaveConstraintCommand input) {
    actor.requireTotalAdmin();
    lockForChange();
    ConstraintRule rule = id == null ? new ConstraintRule() : require(id);
    if (id != null && rule.getType() != input.type()) {
      throw new ManagementFailure(INVALID_REQUEST, "约束类型不能修改。");
    }
    Snapshot state = snapshot();
    Selection selection = new Selection(input.memberIds(), input.dependency());
    validateMembers(state.graph(), input.relation(), selection.referencedIds());
    verifyDirection(id, input.relation(), selection.dependency());
    rule.setName(input.name());
    rule.setType(input.type());
    rule.setRelation(input.relation());
    rule.setStatus(input.status());
    rule.setLimit(input.limit());
    if (ACTIVE.equals(rule.getStatus())) {
      requireValid(evaluate(rule, selection, state, null, null));
    }
    rules.save(rule);
    members.replace(rule.getId(), rule.getRelation(), selection);
    logs.recordGlobalChange(actor, id == null ? "新增约束" : "编辑约束", rule.getName(),
        TARGET, rule.getId(), rule.getName());
    return detail(rule, selection, state, 1, 20);
  }

  /** 启用前检查存量，停用立即解除规则限制。 */
  @Transactional
  public ConstraintResult changeStatus(SessionUser actor, long id, String status) {
    actor.requireTotalAdmin();
    lockForChange();
    ConstraintRule rule = require(id);
    Selection selection = members.get(id);
    Snapshot state = snapshot();
    if (ACTIVE.equals(status)) {
      requireValid(evaluate(rule, selection, state, null, null));
    }
    rule.setStatus(status);
    logs.recordGlobalChange(actor, "修改约束状态", status, TARGET, id, rule.getName());
    return detail(rule, selection, state, 1, 20);
  }

  /** 删除规则及其成员。 */
  @Transactional
  public void delete(SessionUser actor, long id) {
    actor.requireTotalAdmin();
    lockForChange();
    ConstraintRule rule = require(id);
    members.delete(id);
    rules.delete(rule);
    logs.recordGlobalChange(actor, "删除约束", rule.getName(), TARGET, id, rule.getName());
  }

  /** 角色、权限或继承修改后同时校验两类关系。 */
  @Transactional(propagation = Propagation.MANDATORY)
  public void validate(SessionUser actor) {
    validateRules(actor, null);
  }

  /** 单人或批量的用户授权变动只影响用户与角色关系。 */
  @Transactional(propagation = Propagation.MANDATORY)
  public void validateAssignments(SessionUser actor) {
    validateRules(actor, USER_ROLE);
  }

  /** 在当前写事务内读取新配置，冲突时抛出异常以触发回滚。 */
  private void validateRules(SessionUser actor, Relation relation) {
    List<ConstraintRule> active = rules.findByStatusOrderByIdAsc(ACTIVE).stream()
        .filter(rule -> relation == null || rule.getRelation() == relation)
        .toList();
    if (active.isEmpty()) {
      return;
    }
    Map<Long, Selection> selections = members.getAll(active.stream().map(ConstraintRule::getId).toList());
    Snapshot state = snapshot();
    Set<Long> scope = actor.totalAdmin() ? null : departments.managedDepartments(actor, null).stream()
        .map(Department::getId).collect(Collectors.toSet());
    List<Violation> violations = new ArrayList<>();
    for (ConstraintRule rule : active) {
      violations.addAll(evaluate(rule, selections.get(rule.getId()), state, relation, scope));
    }
    requireValid(violations);
  }

  /** 批量读出角色、用户和直接授权以计算全量人数。 */
  private Snapshot snapshot() {
    Graph graph = permissions.load();
    Map<Long, UserAccount> accounts = users.findAll().stream()
        .filter(user -> user.getDeletedAt() == null && ACTIVE.equals(user.getStatus()))
        .collect(Collectors.toMap(UserAccount::getId, Function.identity()));
    Map<Long, List<Long>> assigned = assignments.findAll().stream()
        .filter(link -> accounts.containsKey(link.getUserId()))
        .collect(Collectors.groupingBy(UserRole::getUserId,
            Collectors.mapping(UserRole::getRoleId, Collectors.toList())));
    Map<Long, Set<Long>> effectiveRoles = new TreeMap<>();
    accounts.forEach((id, user) -> {
      List<Long> direct = assigned.getOrDefault(id, List.of());
      integrity.verifyUser(user, direct);
      if (!direct.isEmpty()) {
        effectiveRoles.put(id, permissions.enabledAncestors(graph, direct));
      }
    });
    return new Snapshot(graph, accounts, effectiveRoles);
  }

  /** 一次校验中的有效角色、权限和账号。 */
  private record Snapshot(Graph graph, Map<Long, UserAccount> users, Map<Long, Set<Long>> effectiveRoles) {}

  /** 依据规则类型选择人数计算或集合判定。 */
  private List<Violation> evaluate(ConstraintRule rule, Selection selection, Snapshot state,
                                   Relation affectedRelation, Set<Long> scope) {
    if (rule.getType() == Type.CARDINALITY) {
      List<Long> ids = selection.memberIds();
      List<Subject> holders = holders(rule.getRelation(), ids.getFirst(), state);
      return holders.size() > rule.getLimit() ? List.of(violation(rule, ids, null, null, null,
          holders, state, rule.getRelation() == USER_ROLE ? scope : null, holders.size())) : List.of();
    }

    List<Violation> found = new ArrayList<>();
    if (rule.getRelation() == USER_ROLE) {
      state.effectiveRoles().forEach((id, effective) -> {
        UserAccount user = state.users().get(id);
        addGroupViolation(found, rule, selection, effective,
            new Subject(id, protection.name(user)), state, scope);
      });
      if (affectedRelation != null || rule.getType() != Type.MUTUAL_EXCLUSION) {
        return found;
      }
    }

    for (Role role : state.graph().roles().values()) {
      if (!Role.BUSINESS.equals(role.getRoleType())) {
        continue;
      }
      Set<Long> effective = rule.getRelation() == USER_ROLE
          ? permissions.ancestors(state.graph(), List.of(role.getId()))
          : permissions.effectiveIds(state.graph(), role.getId());
      addGroupViolation(found, rule, selection, effective,
          new Subject(role.getId(), role.getName()), state, null);
    }
    return found;
  }

  /** 分别检查组内互斥和依赖项触发的全部前置项。 */
  private void addGroupViolation(List<Violation> found, ConstraintRule rule, Selection selection,
                                 Set<Long> effective, Subject subject, Snapshot state, Set<Long> scope) {
    Cooccurrence dependency = selection.dependency();
    if (dependency != null) {
      List<Long> missing = dependency.missingFrom(effective);
      if (!missing.isEmpty()) {
        found.add(violation(rule, null, null, dependency.dependentMemberId(), missing,
            List.of(subject), state, scope, null));
      }
      return;
    }
    List<Long> present = selection.memberIds().stream().filter(effective::contains).toList();
    if (present.size() > 1) {
      found.add(violation(rule, selection.memberIds(), present, null, null,
          List.of(subject), state, scope, null));
    }
  }

  /** 保留全量冲突数量，仅向部门管理员展示范围内用户。 */
  private Violation violation(ConstraintRule rule, List<Long> ids, List<Long> present,
                              Long dependent, List<Long> missing,
                              List<Subject> affected, Snapshot state, Set<Long> scope, Integer actual) {
    List<Subject> visible = scope == null ? affected : affected.stream()
        .filter(subject -> scope.contains(state.users().get(subject.id()).getDepartmentId()))
        .toList();
    return new Violation(rule.getId(), rule.getName(), rule.getType(), rule.getRelation(), ids, present,
        dependent, missing, visible, affected.size() - visible.size(), rule.getLimit(), actual);
  }

  /** 用户按有效角色去重计数，权限只按直接配置计数。 */
  private List<Subject> holders(Relation relation, long memberId, Snapshot state) {
    if (relation == ROLE_PERMISSION) {
      return state.graph().direct().entrySet().stream().filter(entry -> entry.getValue().contains(memberId))
          .map(entry -> state.graph().roles().get(entry.getKey()))
          .filter(Objects::nonNull).sorted(Comparator.comparing(Role::getId))
          .map(role -> new Subject(role.getId(), role.getName())).toList();
    }
    return state.effectiveRoles().entrySet().stream().filter(entry -> entry.getValue().contains(memberId))
        .map(entry -> state.users().get(entry.getKey()))
        .map(user -> new Subject(user.getId(), protection.name(user))).toList();
  }

  /** 基数详情的总量独立于当前页。 */
  private ConstraintResult detail(ConstraintRule rule, Selection selection, Snapshot state, int page, int pageSize) {
    Graph graph = state.graph();
    Cooccurrence dependency = selection.dependency();
    List<Member> selected = dependency == null
        ? selection.memberIds().stream().map(id -> describeMember(rule.getRelation(), graph, id)).toList() : null;
    Usage usage = null;
    if (rule.getType() == Type.CARDINALITY) {
      List<Subject> holders = holders(rule.getRelation(), selection.memberIds().getFirst(), state);
      List<Subject> slice = holders.stream().skip((long) (page - 1) * pageSize).limit(pageSize).toList();
      usage = new Usage(rule.getLimit(), holders.size(), new PageResult<>(slice, page, pageSize, holders.size()));
    }
    return new ConstraintResult(rule.getId(), rule.getName(), rule.getType(), rule.getRelation(),
        rule.getStatus(), selected, usage, dependentMember(rule, dependency, graph),
        prerequisiteMembers(rule, dependency, graph));
  }

  private Member dependentMember(ConstraintRule rule, Cooccurrence dependency, Graph graph) {
    return dependency == null ? null : describeMember(rule.getRelation(), graph, dependency.dependentMemberId());
  }

  private List<Member> prerequisiteMembers(ConstraintRule rule, Cooccurrence dependency, Graph graph) {
    return dependency == null ? null : dependency.prerequisiteMemberIds().stream()
        .map(id -> describeMember(rule.getRelation(), graph, id)).toList();
  }

  /** 权限成员附带所属应用，角色成员只返回角色标识和名称。 */
  private Member describeMember(Relation relation, Graph graph, long id) {
    if (relation == USER_ROLE) {
      return new Member(id, graph.roles().get(id).getName(), null, null);
    }
    Permission permission = graph.permissions().get(id);
    BusinessApplication application = graph.applications().get(permission.getApplicationId());
    return new Member(id, permission.getName(), application.getId(), application.getName());
  }

  /** 保证规则引用的是正确类型的已存在成员。 */
  private void validateMembers(Graph graph, Relation relation, List<Long> ids) {
    boolean valid = relation == USER_ROLE
        ? ids.stream().allMatch(id -> graph.roles().containsKey(id)
            && Role.BUSINESS.equals(graph.roles().get(id).getRoleType()))
        : graph.permissions().keySet().containsAll(ids);
    if (!valid) {
      throw new ManagementFailure(INVALID_REQUEST, "成员不存在或不适用于该约束关系。");
    }
  }

  /** 检查同一关系下的全部配置，编辑时使用新边替换旧边。 */
  private void verifyDirection(Long ruleId, Relation relation, Cooccurrence dependency) {
    if (dependency == null) {
      return;
    }
    List<Long> otherIds = rules.findByTypeAndRelationOrderByIdAsc(CO_OCCURRENCE, relation).stream()
        .map(ConstraintRule::getId).filter(id -> !id.equals(ruleId)).toList();
    List<Cooccurrence> others = members.getAll(otherIds).values().stream().map(Selection::dependency).toList();
    if (dependency.createsCycle(others)) {
      throw new ManagementFailure(INVALID_REQUEST, "共现约束不能形成循环依赖。");
    }
  }

  private ConstraintRule require(long id) {
    return rules.findById(id).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "约束规则不存在。"));
  }

  private static void requireValid(List<Violation> violations) {
    if (!violations.isEmpty()) {
      throw new ConstraintFailure(violations);
    }
  }
}
