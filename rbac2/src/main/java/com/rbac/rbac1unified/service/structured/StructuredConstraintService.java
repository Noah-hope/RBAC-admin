package com.rbac.rbac1unified.service.structured;

import com.rbac.rbac1unified.config.AuthorizationIntegrity;
import static com.rbac.rbac1unified.entity.ConstraintRule.Relation.ROLE_PERMISSION;
import static com.rbac.rbac1unified.entity.ConstraintRule.Relation.USER_ROLE;
import static com.rbac.rbac1unified.entity.UserAccount.ACTIVE;
import static com.rbac.rbac1unified.service.ManagementFailure.Reason.INVALID_REQUEST;
import static com.rbac.rbac1unified.service.ManagementFailure.Reason.NOT_FOUND;
import static com.rbac.rbac1unified.service.structured.StructuredDepartmentService.isTotalAdmin;
import static com.rbac.rbac1unified.service.structured.StructuredDepartmentService.requireTotalAdmin;

import com.rbac.rbac1unified.config.DataProtection;
import com.rbac.rbac1unified.dto.ConstraintDTO;
import com.rbac.rbac1unified.entity.BusinessApplication;
import com.rbac.rbac1unified.entity.ConstraintMember;
import com.rbac.rbac1unified.entity.ConstraintRule;
import com.rbac.rbac1unified.entity.Department;
import com.rbac.rbac1unified.entity.Permission;
import com.rbac.rbac1unified.entity.Role;
import com.rbac.rbac1unified.entity.UserAccount;
import com.rbac.rbac1unified.entity.UserRole;
import com.rbac.rbac1unified.entity.ConstraintRule.Relation;
import com.rbac.rbac1unified.entity.ConstraintRule.Type;
import com.rbac.rbac1unified.mapper.ApplicationMapper;
import com.rbac.rbac1unified.mapper.ConstraintMemberMapper;
import com.rbac.rbac1unified.mapper.ConstraintRuleMapper;
import com.rbac.rbac1unified.mapper.UserMapper;
import com.rbac.rbac1unified.mapper.UserRoleMapper;
import com.rbac.rbac1unified.service.ConstraintFailure;
import com.rbac.rbac1unified.service.ConstraintService;
import com.rbac.rbac1unified.service.ManagementFailure;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.service.structured.RolePermissionService.Graph;
import com.rbac.rbac1unified.vo.ConstraintVO;
import com.rbac.rbac1unified.vo.ConstraintVO.Member;
import com.rbac.rbac1unified.vo.ConstraintVO.Subject;
import com.rbac.rbac1unified.vo.ConstraintVO.Summary;
import com.rbac.rbac1unified.vo.ConstraintVO.Usage;
import com.rbac.rbac1unified.vo.ConstraintVO.Violation;
import com.rbac.rbac1unified.vo.PageVO;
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
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 维护约束规则，并在已有业务事务中检查拟保存后的授权关系。 */
@Service
@Profile("structured")
@RequiredArgsConstructor
public class StructuredConstraintService implements ConstraintService {

  private static final String TARGET = "CONSTRAINT";

  private final DataProtection protection;
  private final AuthorizationIntegrity integrity;
  private final ApplicationMapper applications;
  private final ConstraintRuleMapper rules;
  private final ConstraintMemberMapper members;
  private final RolePermissionService permissions;
  private final UserMapper users;
  private final UserRoleMapper assignments;
  private final StructuredDepartmentService departments;
  private final StructuredOperationLogService logs;

  /** 总管理员分页查看规则。 */
  @Transactional(readOnly = true)
  public PageVO<Summary> list(SessionUser actor, Type type, Relation relation, String status,
                              int page, int pageSize) {
    requireTotalAdmin(actor);
    Page<Summary> result = rules.search(type, relation, status, PageRequest.of(page - 1, pageSize))
        .map(rule -> new Summary(rule.getId(), rule.getName(), rule.getType(), rule.getRelation(), rule.getStatus()));
    return new PageVO<>(result.getContent(), page, pageSize, result.getTotalElements());
  }

  /** 返回成员名称与按当前关系计算的使用量。 */
  @Transactional(readOnly = true)
  public ConstraintVO get(SessionUser actor, long id, int page, int pageSize) {
    requireTotalAdmin(actor);
    ConstraintRule rule = require(id);
    return detail(rule, memberIds(id), snapshot(), page, pageSize);
  }

  /** 在读取待变更关系前锁定权限中心，防止两个事务同时使用同一约束名额。 */
  public void lockForChange() {
    applications.findByCodeForUpdate(BusinessApplication.PERMISSION_CENTER).orElseThrow();
  }

  /** 校验拟启用规则后保存新增或编辑。 */
  @Transactional
  public ConstraintVO save(SessionUser actor, Long id, ConstraintDTO input) {
    requireTotalAdmin(actor);
    lockForChange();
    ConstraintRule rule = id == null ? new ConstraintRule() : require(id);
    Snapshot state = snapshot();
    List<Long> ids = input.memberIds();
    validateMembers(state.graph(), input.relation(), ids);
    rule.setName(input.name());
    rule.setType(input.type());
    rule.setRelation(input.relation());
    rule.setStatus(input.status());
    rule.setLimit(input.limit());
    if (ACTIVE.equals(rule.getStatus())) {
      requireValid(evaluate(rule, ids, state, null, null));
    }
    rules.save(rule);
    List<ConstraintMember> existing = id == null ? List.of() : members.findByConstraintIdOrderByIdAsc(id);
    List<ConstraintMember> retained = existing.stream()
        .filter(member -> ids.contains(member.memberId())
            && (rule.getRelation() == USER_ROLE ? member.getRoleId() != null : member.getPermissionId() != null))
        .toList();
    members.deleteAll(existing.stream().filter(member -> !retained.contains(member)).toList());
    Set<Long> retainedIds = retained.stream().map(ConstraintMember::memberId).collect(Collectors.toSet());
    for (Long memberId : ids.stream().filter(value -> !retainedIds.contains(value)).toList()) {
      ConstraintMember member = new ConstraintMember();
      member.setConstraintId(rule.getId());
      if (rule.getRelation() == USER_ROLE) {
        member.setRoleId(memberId);
      } else {
        member.setPermissionId(memberId);
      }
      members.save(member);
    }
    logs.recordGlobalChange(actor, id == null ? "新增约束" : "编辑约束", rule.getName(),
        TARGET, rule.getId(), rule.getName());
    return detail(rule, ids, state, 1, 20);
  }

  /** 启用前检查存量，停用立即解除规则限制。 */
  @Transactional
  public ConstraintVO changeStatus(SessionUser actor, long id, String status) {
    requireTotalAdmin(actor);
    lockForChange();
    ConstraintRule rule = require(id);
    List<Long> ids = memberIds(id);
    Snapshot state = snapshot();
    if (ACTIVE.equals(status)) {
      requireValid(evaluate(rule, ids, state, null, null));
    }
    rule.setStatus(status);
    logs.recordGlobalChange(actor, "修改约束状态", status, TARGET, id, rule.getName());
    return detail(rule, ids, state, 1, 20);
  }

  /** 删除规则及其成员。 */
  @Transactional
  public void delete(SessionUser actor, long id) {
    requireTotalAdmin(actor);
    lockForChange();
    ConstraintRule rule = require(id);
    members.deleteAll(members.findByConstraintIdOrderByIdAsc(id));
    rules.delete(rule);
    logs.recordGlobalChange(actor, "删除约束", rule.getName(), TARGET, id, rule.getName());
  }

  /** 角色、权限或继承修改后同时校验两类关系。 */
  public void validate(SessionUser actor) {
    validateRules(actor, null);
  }

  /** 单人或批量的用户授权变动只影响用户与角色关系。 */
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
    Map<Long, List<Long>> ids = members.findByConstraintIdInOrderByIdAsc(
            active.stream().map(ConstraintRule::getId).toList()).stream()
        .collect(Collectors.groupingBy(ConstraintMember::getConstraintId,
            Collectors.mapping(ConstraintMember::memberId, Collectors.toList())));
    Snapshot state = snapshot();
    Set<Long> scope = isTotalAdmin(actor) ? null : departments.managedDepartments(actor, null).stream()
        .map(Department::getId).collect(Collectors.toSet());
    List<Violation> violations = new ArrayList<>();
    for (ConstraintRule rule : active) {
      violations.addAll(evaluate(rule, ids.getOrDefault(rule.getId(), List.of()), state, relation, scope));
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
  private List<Violation> evaluate(ConstraintRule rule, List<Long> ids, Snapshot state,
                                   Relation affectedRelation, Set<Long> scope) {
    if (rule.getType().countsHolders()) {
      List<Subject> holders = holders(rule.getRelation(), ids.getFirst(), state);
      return rule.getType().violated(holders.size(), 1, rule.getLimit())
          ? List.of(violation(rule, ids, null, holders, state, rule.getRelation() == USER_ROLE ? scope : null, holders.size())) : List.of();
    }

    List<Violation> found = new ArrayList<>();
    if (rule.getRelation() == USER_ROLE) {
      state.effectiveRoles().forEach((id, effective) -> {
        UserAccount user = state.users().get(id);
        addGroupViolation(found, rule, ids, effective,
            new Subject(id, protection.name(user)), state, scope);
      });
      if (affectedRelation != null || !rule.getType().checksInheritance()) {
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
      addGroupViolation(found, rule, ids, effective,
          new Subject(role.getId(), role.getName()), state, null);
    }
    return found;
  }

  /** 同一对象的权项按 ID 去重后检查交集。 */
  private void addGroupViolation(List<Violation> found, ConstraintRule rule, List<Long> ids,
                                 Set<Long> effective, Subject subject, Snapshot state, Set<Long> scope) {
    List<Long> present = ids.stream().filter(effective::contains).toList();
    if (rule.getType().violated(present.size(), ids.size(), null)) {
      found.add(violation(rule, ids, present, List.of(subject), state, scope, null));
    }
  }

  /** 保留全量冲突数量，仅向部门管理员展示范围内用户。 */
  private Violation violation(ConstraintRule rule, List<Long> ids, List<Long> present,
                              List<Subject> affected, Snapshot state, Set<Long> scope, Integer actual) {
    List<Subject> visible = scope == null ? affected : affected.stream()
        .filter(subject -> scope.contains(state.users().get(subject.id()).getDepartmentId()))
        .toList();
    List<Long> missing = !rule.getType().reportsMissing()
        ? null : ids.stream().filter(id -> !present.contains(id)).toList();
    return new Violation(rule.getId(), rule.getName(), rule.getType(), rule.getRelation(), ids, present,
        missing, visible, affected.size() - visible.size(), rule.getLimit(), actual);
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
  private ConstraintVO detail(ConstraintRule rule, List<Long> ids, Snapshot state, int page, int pageSize) {
    Graph graph = state.graph();
    List<Member> selected = ids.stream().map(id -> {
      if (rule.getRelation() == USER_ROLE) {
        return new Member(id, graph.roles().get(id).getName(), null, null);
      }
      Permission permission = graph.permissions().get(id);
      BusinessApplication application = graph.applications().get(permission.getApplicationId());
      return new Member(id, permission.getName(), application.getId(), application.getName());
    }).toList();
    Usage usage = null;
    if (rule.getType().countsHolders()) {
      List<Subject> holders = holders(rule.getRelation(), ids.getFirst(), state);
      List<Subject> slice = holders.stream().skip((long) (page - 1) * pageSize).limit(pageSize).toList();
      usage = new Usage(rule.getLimit(), holders.size(), new PageVO<>(slice, page, pageSize, holders.size()));
    }
    return new ConstraintVO(rule.getId(), rule.getName(), rule.getType(), rule.getRelation(),
        rule.getStatus(), selected, usage);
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

  private List<Long> memberIds(long id) {
    return members.findByConstraintIdOrderByIdAsc(id).stream().map(ConstraintMember::memberId).toList();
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
