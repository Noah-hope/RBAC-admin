package com.rbac2.unified.service.ddd.application.role;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.ddd.application.constraint.ConstraintResultMapper;
import com.rbac2.unified.service.ddd.domain.model.Api;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints.Snapshot;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule;
import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.model.PermissionDefinition;
import com.rbac2.unified.service.ddd.domain.model.PermissionRequest;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.model.RoleChange;
import com.rbac2.unified.service.ddd.domain.model.RoleConfiguration;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.RoleType;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.ddd.domain.repository.ApiRepository;
import com.rbac2.unified.service.ddd.domain.repository.ApplicationDirectory;
import com.rbac2.unified.service.ddd.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRequestRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.ddd.domain.repository.UserRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.role.RoleUseCase;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.port.role.query.ListRolesQuery;
import com.rbac2.unified.service.port.role.result.RoleDetailsResult;
import com.rbac2.unified.service.port.role.result.RoleSummaryResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 应用服务：角色相关用例。
 *
 * <p>只负责编排：检查操作者身份、开启事务、通过仓储取出聚合、调用聚合的业务方法、保存聚合、写操作记录。
 * 继承、循环、按钮菜单、删除等业务规则都在 {@link Role} 和 {@link RoleHierarchy} 中（GRASP 控制器）。
 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddRoleService implements RoleUseCase {
  private final PermissionRequestRepository requests;
  private final DepartmentRepository departments;
  private final BusinessApplicationRepository businessApplications;
  private final ApiRepository apis;
  private final RoleRepository roles;
  private final PermissionRepository permissions;
  private final UserRepository users;
  private final ApplicationDirectory applications;
  private final RoleResultMapper roleMapper;
  private final OperationLogWriter recorder;
  private final AuthorizationRuleRepository rules;
  private final ConstraintResultMapper constraintMapper;
  private final AuthorizationConstraints policy = new AuthorizationConstraints();

  /** 分页查询角色。部门管理员只能查询业务角色。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<RoleSummaryResult> list(SessionUser actor, ListRolesQuery query) {
    int page = query.page();
    int pageSize = query.pageSize();
    String keyword = query.keyword();
    RoleType type = query.roleType() == null ? null : RoleType.valueOf(query.roleType());
    actor.requireAdministrator();
    type = Role.visibleType(type, actor.totalAdmin());
    DomainPage<Role> result = roles.search(keyword, type, page, pageSize);
    RoleHierarchy hierarchy = roles.loadHierarchy();
    PermissionCatalog catalog = permissions.loadCatalog();
    Map<Long, String> applicationNames = applications.namesById();
    return new PageResult<>(
        result.items().stream()
            .map(role -> roleMapper.summary(role, hierarchy, catalog, applicationNames)).toList(),
        page,
        pageSize,
        result.total());
  }

  /** 查询角色详情。部门管理员只能查询业务角色。 */
  @Override
  @Transactional(readOnly = true)
  public RoleDetailsResult get(SessionUser actor, long roleId) {
    actor.requireAdministrator();
    Role role = roles.findById(roleId).orElseThrow(() -> notFound("角色不存在。"));
    Role.visibleType(role.getType(), actor.totalAdmin());
    RoleHierarchy hierarchy = roles.loadHierarchy();
    PermissionCatalog catalog = permissions.loadCatalog();
    RoleDetailsResult details = roleMapper.details(
        role, hierarchy, catalog, users.countHolding(role.getId()), applications.namesById());
    RoleHierarchy.Authorization authorization = hierarchy.roleAuthorization(
        role.getId(), catalog, businessApplications.findAll());
    Map<Long, List<PermissionDefinition>> definitionsByApp = new HashMap<>();
    Map<Long, List<Api>> apisByApp = new HashMap<>();
    for (RoleHierarchy.ApplicationGrants group : authorization.applications()) {
      long appId = group.application().getId();
      definitionsByApp.put(appId, permissions.findByApplication(appId));
      apisByApp.put(appId, apis.findByApplication(appId));
    }
    return details.withAuthorization(role.getStatus().name(),
        roleMapper.toAuthorizationResult(hierarchy, authorization, definitionsByApp, apisByApp).applications());
  }

  /** 总管理员新增业务角色，同时配置直接权限和继承角色，并写入全局操作记录。 */
  @Override
  @Transactional
  public RoleDetailsResult create(SessionUser actor, ConfigureRoleCommand input) {
    actor.requireTotalAdmin();
    RoleConfiguration configuration = RoleConfiguration.of(input.getName(), input.getDescription(),
        input.getPermissionIds(), input.getInheritedRoleIds());
    rules.lockChanges();
    RoleHierarchy hierarchy = roles.loadHierarchy();
    Role role =
        Role.createBusiness(configuration, hierarchy, permissions.loadCatalog());
    roles.save(role);
    validateConstraints(actor, false);
    recorder.recordGlobal(
        actor,
        "新增角色",
        "配置直接权限 ID "
            + new TreeSet<>(input.getPermissionIds())
            + "，继承角色 "
            + roleNames(hierarchy, input.getInheritedRoleIds()),
        new Target("ROLE", role.getId(), role.getName()));
    return details(role);
  }

  /**
   * 总管理员修改业务角色。
   *
   * <p>直接权限和继承关系一起校验、在同一事务中保存；形成循环时整次操作失败，原配置不变。
   * 配置有变化才写操作记录；本角色及其后代角色的持有人都重新结算待审核申请。
   */
  @Override
  @Transactional
  public RoleDetailsResult update(SessionUser actor, long roleId, ConfigureRoleCommand input) {
    actor.requireTotalAdmin();
    RoleConfiguration configuration = RoleConfiguration.of(input.getName(), input.getDescription(),
        input.getPermissionIds(), input.getInheritedRoleIds());
    rules.lockChanges();
    Role role = roles.findForUpdate(roleId).orElseThrow(() -> notFound("业务角色不存在。"));
    RoleHierarchy hierarchy = roles.loadHierarchy();
    Set<Long> affectedRoles = hierarchy.descendantsIncluding(roleId);
    RoleChange change =
        role.reconfigure(configuration, hierarchy, permissions.loadCatalog());
    roles.save(role);
    validateConstraints(actor, false);
    if (!change.isEmpty())
      recorder.recordGlobal(
          actor, "修改角色", describe(change, hierarchy), new Target("ROLE", role.getId(), role.getName()));
    settlePendingRequests(users.findIdsHoldingAny(affectedRoles));
    return details(role);
  }

  /** 总管理员删除角色并清理其权限关联，保留权限定义。 */
  @Override
  @Transactional
  public void delete(SessionUser actor, long roleId) {
    actor.requireTotalAdmin();
    rules.lockChanges();
    Role role = roles.findForUpdate(roleId).orElseThrow(() -> notFound("业务角色不存在。"));
    role.ensureDeletable(users.countHolding(roleId), roles.loadHierarchy());
    role.ensureUnreferenced(roles.referencedByRule(roleId));
    roles.delete(role);
    recorder.recordGlobal(
        actor, "删除角色", "删除无用户关联且无继承关系的业务角色", new Target("ROLE", role.getId(), role.getName()));
  }

  /** 按保存后的最新继承关系组装角色详情。 */
  private RoleDetailsResult details(Role role) {
    Map<Long, String> applicationNames = applications.namesById();
    return roleMapper.details(
        role, roles.loadHierarchy(), permissions.loadCatalog(), users.countHolding(role.getId()), applicationNames);
  }

  /** 把角色变更描述为操作记录的中文明细，只列出实际变化的部分。 */
  private static String describe(RoleChange change, RoleHierarchy hierarchy) {
    List<String> parts = new ArrayList<>();
    if (change.nameChanged())
      parts.add("名称从「" + change.oldName() + "」改为「" + change.newName() + "」");
    if (change.descriptionChanged())
      parts.add("说明从「" + change.oldDescription() + "」改为「" + change.newDescription() + "」");
    if (change.permissionsChanged())
      parts.add(
          "直接权限从 "
              + new TreeSet<>(change.oldPermissionIds())
              + " 改为 "
              + new TreeSet<>(change.newPermissionIds()));
    if (change.parentsChanged())
      parts.add(
          "继承角色从 "
              + roleNames(hierarchy, change.oldParentRoleIds())
              + " 改为 "
              + roleNames(hierarchy, change.newParentRoleIds()));
    return String.join("，", parts);
  }

  /** 把角色 ID 列表格式化为「名称（ID=n）」并用顿号连接；空列表写作「无」。 */
  private static String roleNames(RoleHierarchy hierarchy, Collection<Long> ids) {
    return ids.isEmpty()
        ? "无"
        : RoleResultMapper.refs(hierarchy, ids).stream()
            .map(role -> role.name() + "（ID=" + role.id() + "）")
            .collect(Collectors.joining("、"));
  }

  /** 构造资源不存在的业务异常。 */
  private static ManagementFailure notFound(String detail) {
    return new ManagementFailure(NOT_FOUND, detail);
  }

  /** 使用事务中的授权结果检查所有受影响规则。 */
  private void validateConstraints(SessionUser actor, boolean assignmentsOnly) {
    List<AuthorizationRule> active = rules.findActive();
    if (!policy.hasApplicableRules(active, assignmentsOnly)) {
      return;
    }
    List<Role> currentRoles = roles.findAll();
    Snapshot state = new Snapshot(currentRoles, RoleHierarchy.of(currentRoles),
        users.findAll(), permissions.loadCatalog());
    Set<Long> scope = actor.totalAdmin() ? null : departments.loadTree().scopeOf(actor);
    constraintMapper.rejectIfAny(policy.evaluateVisible(active, state, assignmentsOnly, scope));
  }

  /** 在授权变更事务中读取最新权限，只保存本次结算发生变化的申请。 */
  private void settlePendingRequests(Collection<Long> userIds) {
    if (userIds.isEmpty()) {
      return;
    }
    List<PermissionRequest> pending = requests.findPendingByApplicants(userIds);
    if (pending.isEmpty()) {
      return;
    }
    List<User> applicants = users.findAllById(
        pending.stream().map(PermissionRequest::getApplicantUserId).distinct().toList());
    List<PermissionRequest> settled = PermissionRequest.settleAll(pending, applicants, roles.loadHierarchy());
    if (!settled.isEmpty()) {
      requests.saveStatuses(settled);
    }
  }
}
