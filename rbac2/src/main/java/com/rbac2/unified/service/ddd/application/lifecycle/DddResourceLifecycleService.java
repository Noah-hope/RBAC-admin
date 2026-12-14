package com.rbac2.unified.service.ddd.application.lifecycle;

import com.rbac2.unified.service.ddd.application.constraint.ConstraintResultMapper;
import com.rbac2.unified.service.ddd.application.role.RoleResultMapper;
import com.rbac2.unified.service.ddd.domain.model.Api;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints.Snapshot;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule;
import com.rbac2.unified.service.ddd.domain.model.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.model.PermissionDefinition;
import com.rbac2.unified.service.ddd.domain.model.ResourceRemoval;
import com.rbac2.unified.service.ddd.domain.model.ResourceStatus;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.ddd.domain.repository.ApiRepository;
import com.rbac2.unified.service.ddd.domain.repository.ApplicationDirectory;
import com.rbac2.unified.service.ddd.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.ResourceReferences;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.ddd.domain.repository.SessionStore;
import com.rbac2.unified.service.ddd.domain.repository.UserRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.UserTarget;
import com.rbac2.unified.service.port.lifecycle.ResourceLifecycleUseCase;
import com.rbac2.unified.service.port.role.result.RoleDetailsResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 编排资源删除，先检查跨聚合引用，再清理应用目录并记录审计。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddResourceLifecycleService implements ResourceLifecycleUseCase {
  private final RoleRepository roles;
  private final ApplicationDirectory directory;
  private final RoleResultMapper roleMapper;
  private final AuthorizationRuleRepository rules;
  private final ConstraintResultMapper constraintMapper;
  private final AuthorizationConstraints policy = new AuthorizationConstraints();
  private final UserRepository users;
  private final DepartmentRepository departments;
  private final BusinessApplicationRepository applications;
  private final PermissionRepository permissions;
  private final ApiRepository apis;
  private final ResourceReferences references;
  private final SessionStore sessions;
  private final OperationLogWriter recorder;

  /** 删除用户保留已处理申请和审计快照。 */
  @Override
  @Transactional
  public void deleteUser(SessionUser actor, long id) {
    actor.requireAdministrator();
    rules.lockChanges();
    User user = users.findOrganizationUsersForUpdate(List.of(id)).stream().findFirst()
        .orElseThrow(() -> notFound("用户不存在。"));
    departments.loadTree().requireManagedDepartment(actor, user.getDepartmentId());
    ResourceRemoval.requireUnreferencedUser(references.userReferenced(id));
    user.disableForDeletion();
    users.delete(user);
    sessions.revokeAllOf(id);
    recorder.recordUserScope(actor, "删除用户", "已从组织和授权查询中移除。", List.of(new UserTarget(user.getId(), user.getName(), user.getDepartmentId())));
  }

  /** 删除接入应用及其无人引用的目录。 */
  @Override
  @Transactional
  public void deleteApplication(SessionUser actor, long id) {
    actor.requireTotalAdmin();
    rules.lockChanges();
    BusinessApplication app = applications.findById(id).orElseThrow(() -> notFound("应用不存在。"));
    app.ensureDeletable();
    List<PermissionDefinition> entries = permissions.findByApplication(id);
    ResourceRemoval.requireUnreferencedPermissions(
        references.permissionsReferenced(entries.stream().map(PermissionDefinition::getId).toList()));
    entries.stream().sorted(Comparator.comparing(permission -> permission.getParentId() == null))
        .forEach(permissions::delete);
    apis.findByApplication(id).forEach(apis::delete);
    applications.delete(app);
    recorder.recordGlobal(actor, "删除应用", app.getName(), new Target("APPLICATION", app.getId(), app.getName()));
  }

  /** 删除权限及其接口关联，菜单必须先移除下级按钮。 */
  @Override
  @Transactional
  public void deletePermission(SessionUser actor, long appId, long id) {
    actor.requireTotalAdmin();
    rules.lockChanges();
    PermissionDefinition permission = permissions.findInApplication(appId, id)
        .orElseThrow(() -> notFound("权限不存在。"));
    permission.requireEditable();
    ResourceRemoval.requireLeaf(id, permissions.findByApplication(appId));
    ResourceRemoval.requireUnreferencedPermissions(references.permissionsReferenced(List.of(id)));
    permissions.delete(permission);
    recorder.recordGlobal(actor, "删除权限", permission.getName(), new Target("PERMISSION", permission.getId(), permission.getName()));
  }

  private ManagementFailure notFound(String message) {
    return new ManagementFailure(ManagementFailure.Reason.NOT_FOUND, message);
  }

  /** 变更角色状态并返回最新的授权详情。 */
  @Override
  @Transactional
  public RoleDetailsResult changeRoleStatus(SessionUser actor, long id, String status) {
    ResourceStatus target = ResourceStatus.valueOf(status);
    actor.requireTotalAdmin();
    rules.lockChanges();
    Role role = roles.findForUpdate(id).orElseThrow(() -> notFound("角色不存在。"));
    if (role.changeStatus(target)) {
      roles.save(role);
      validateConstraints(actor, false);
      recorder.recordGlobal(actor, "修改角色状态", target.name(), new Target("ROLE", role.getId(), role.getName()));
    }
    RoleHierarchy hierarchy = roles.loadHierarchy();
    PermissionCatalog catalog = permissions.loadCatalog();
    RoleDetailsResult details = roleMapper.details(
        role, hierarchy, catalog, users.countHolding(role.getId()), directory.namesById());
    RoleHierarchy.Authorization authorization = hierarchy.roleAuthorization(
        role.getId(), catalog, applications.findAll());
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
}
