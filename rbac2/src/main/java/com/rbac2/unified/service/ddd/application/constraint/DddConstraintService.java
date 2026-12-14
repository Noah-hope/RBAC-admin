package com.rbac2.unified.service.ddd.application.constraint;

import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints.Snapshot;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints.Subject;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule.Relation;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule.Type;
import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import com.rbac2.unified.service.ddd.domain.model.Permission;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.model.ResourceStatus;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.repository.ApplicationDirectory;
import com.rbac2.unified.service.ddd.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.ddd.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.ddd.domain.repository.UserRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.constraint.ConstraintUseCase;
import com.rbac2.unified.service.port.constraint.command.SaveConstraintCommand;
import com.rbac2.unified.service.port.constraint.query.GetConstraintQuery;
import com.rbac2.unified.service.port.constraint.query.ListConstraintsQuery;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Member;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Summary;
import com.rbac2.unified.service.port.constraint.type.ConstraintType;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 管理约束聚合，并在授权事务内将当前快照交给领域服务校验。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddConstraintService implements ConstraintUseCase {
  private final ConstraintResultMapper constraintMapper;
  private final AuthorizationRuleRepository rules;
  private final RoleRepository roles;
  private final UserRepository users;
  private final PermissionRepository permissions;
  private final DepartmentRepository departments;
  private final ApplicationDirectory applications;
  private final OperationLogWriter recorder;
  private final AuthorizationConstraints policy = new AuthorizationConstraints();

  /** 管理配置的分页查询。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<ConstraintResult.Summary> list(SessionUser actor, ListConstraintsQuery query) {
    Type type = query.type() == null ? null : Type.valueOf(query.type().name());
    Relation relation = query.relation() == null ? null : Relation.valueOf(query.relation().name());
    ResourceStatus status = query.status() == null ? null : ResourceStatus.valueOf(query.status());
    int page = query.page();
    int pageSize = query.pageSize();
    actor.requireTotalAdmin();
    DomainPage<AuthorizationRule> found = rules.search(type, relation, status, page, pageSize);
    boolean describeDirection = found.items().stream().anyMatch(rule -> rule.getDependency() != null);
    RoleHierarchy hierarchy = describeDirection ? RoleHierarchy.of(roles.findAll()) : null;
    PermissionCatalog catalog = describeDirection ? permissions.loadCatalog() : null;
    Map<Long, String> applicationNames = describeDirection ? applications.namesById() : Map.of();
    return new PageResult<>(found.items().stream()
        .map(rule -> summary(rule, hierarchy, catalog, applicationNames)).toList(),
        page, pageSize, found.total());
  }

  /** 查询成员和当前名额占用。 */
  @Override
  @Transactional(readOnly = true)
  public ConstraintResult get(SessionUser actor, GetConstraintQuery query) {
    long id = query.id();
    int page = query.page();
    int pageSize = query.pageSize();
    actor.requireTotalAdmin();
    return details(require(id), snapshot(), page, pageSize);
  }

  /** 根据当前授权关系验证新配置，再保存。 */
  @Override
  @Transactional
  public ConstraintResult save(SessionUser actor, Long id, SaveConstraintCommand input) {
    AuthorizationRule rule = new AuthorizationRule(id, input.name(), AuthorizationRule.Type.valueOf(input.type().name()),
        AuthorizationRule.Relation.valueOf(input.relation().name()), ResourceStatus.valueOf(input.status()),
        input.memberIds(), input.limit(), input.dependency());
    actor.requireTotalAdmin();
    rules.lockChanges();
    if (rule.getId() != null) {
      require(rule.getId()).requireSameType(rule);
    }
    Snapshot state = snapshot();
    policy.validateConfiguration(rule, state,
        rule.getDependency() == null ? List.of() : rules.findCooccurrences(rule.getRelation()));
    constraintMapper.rejectIfAny(policy.evaluateEnabled(rule, state));
    AuthorizationRule saved = rules.save(rule);
    record(actor, saved, rule.getId() == null ? "新增约束" : "编辑约束");
    return details(saved, state, 1, 20);
  }

  /** 启用前验证历史配置。 */
  @Override
  @Transactional
  public ConstraintResult changeStatus(SessionUser actor, long id, String status) {
    actor.requireTotalAdmin();
    rules.lockChanges();
    AuthorizationRule rule = require(id).withStatus(ResourceStatus.valueOf(status));
    Snapshot state = snapshot();
    constraintMapper.rejectIfAny(policy.evaluateEnabled(rule, state));
    record(actor, rules.save(rule), "修改约束状态");
    return details(rule, state, 1, 20);
  }

  /** 删除授权约束配置。 */
  @Override
  @Transactional
  public void delete(SessionUser actor, long id) {
    actor.requireTotalAdmin();
    rules.lockChanges();
    AuthorizationRule rule = require(id);
    rules.delete(rule);
    record(actor, rule, "删除约束");
  }

  /** 仅对基数约束统计持有人，并按请求页返回。 */
  private ConstraintResult details(AuthorizationRule rule, Snapshot state, int page, int pageSize) {
    Map<Long, String> applicationNames = applications.namesById();
    Summary summary = summary(rule, state.hierarchy(), state.catalog(), applicationNames);
    List<Member> entries = rule.getDependency() == null ? rule.getMemberIds().stream()
        .map(id -> describeMember(rule.getRelation(), id, state.hierarchy(), state.catalog(), applicationNames))
        .toList() : null;
    ConstraintResult.Usage usage = null;
    if (rule.getType().countsHolders()) {
      List<Subject> all = policy.holders(rule, state);
      List<ConstraintResult.Subject> holders = all.stream().skip((long) (page - 1) * pageSize).limit(pageSize)
          .map(subject -> new ConstraintResult.Subject(subject.id(), subject.name())).toList();
      usage = new ConstraintResult.Usage(rule.getLimit(), all.size(),
          new PageResult<>(holders, page, pageSize, all.size()));
    }
    return new ConstraintResult(summary.id(), summary.name(), summary.type(), summary.relation(), summary.status(),
        entries, usage, summary.dependentMember(), summary.prerequisiteMembers());
  }

  /** 共现规则的列表和详情使用相同的依赖方向。 */
  private Summary summary(AuthorizationRule rule, RoleHierarchy hierarchy, PermissionCatalog catalog,
      Map<Long, String> applicationNames) {
    Member dependent = null;
    List<Member> prerequisites = null;
    if (rule.getDependency() != null) {
      dependent = describeMember(rule.getRelation(), rule.getDependency().dependentMemberId(),
          hierarchy, catalog, applicationNames);
      prerequisites = rule.getDependency().prerequisiteMemberIds().stream()
          .map(id -> describeMember(rule.getRelation(), id, hierarchy, catalog, applicationNames)).toList();
    }
    return new Summary(rule.getId(), rule.getName(), ConstraintType.Type.valueOf(rule.getType().name()),
        ConstraintType.Relation.valueOf(rule.getRelation().name()), rule.getStatus().name(), dependent, prerequisites);
  }

  /** 将角色名称或带应用信息的权限名称填入可读结果。 */
  private Member describeMember(Relation relation, long id, RoleHierarchy hierarchy, PermissionCatalog catalog,
      Map<Long, String> applicationNames) {
    if (relation == Relation.USER_ROLE) {
      return new Member(id, hierarchy.nameOf(id), null, null);
    }
    Permission permission = catalog.get(id);
    return new Member(id, permission.name(), permission.applicationId(), applicationNames.get(permission.applicationId()));
  }

  private AuthorizationRule require(long id) {
    return rules.findById(id).orElseThrow(() ->
        new ManagementFailure(ManagementFailure.Reason.NOT_FOUND, "约束规则不存在。"));
  }

  /** 在当前事务内加载规则评估需要的角色、用户和权限。 */
  private Snapshot snapshot() {
    List<Role> currentRoles = roles.findAll();
    return new Snapshot(currentRoles, RoleHierarchy.of(currentRoles), users.findAll(), permissions.loadCatalog());
  }

  private void record(SessionUser actor, AuthorizationRule rule, String action) {
    recorder.recordGlobal(actor, action, rule.getName(), new Target("CONSTRAINT", rule.getId(), rule.getName()));
  }
}
