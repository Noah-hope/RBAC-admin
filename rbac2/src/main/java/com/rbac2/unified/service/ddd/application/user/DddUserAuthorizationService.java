package com.rbac2.unified.service.ddd.application.user;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.ddd.application.constraint.ConstraintResultMapper;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints.Snapshot;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule;
import com.rbac2.unified.service.ddd.domain.model.PermissionRequest;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.model.RoleAssignmentChange;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.ddd.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.ddd.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRequestRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.ddd.domain.repository.UserRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.UserTarget;
import com.rbac2.unified.service.port.user.UserAuthorizationUseCase;
import com.rbac2.unified.service.port.user.command.ChangeUserRolesCommand;
import com.rbac2.unified.service.port.user.result.BatchRoleResult;
import com.rbac2.unified.service.port.user.result.UserRoleResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 应用服务：用户角色关联。分配和解除在同一事务中完成，保存成功后立即生效。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddUserAuthorizationService implements UserAuthorizationUseCase {
  private final PermissionRequestRepository requests;
  private final PermissionRepository permissions;
  private final UserRepository users;
  private final RoleRepository roles;
  private final DepartmentRepository departments;
  private final OperationLogWriter recorder;
  private final AuthorizationRuleRepository rules;
  private final ConstraintResultMapper constraintMapper;
  private final AuthorizationConstraints policy = new AuthorizationConstraints();

  /**
   * 提交用户最终拥有的业务角色列表，只新增或解除发生变化的关联；空列表表示解除全部业务角色。
   *
   * <p>有变化才写操作记录；保存后结算该用户的待审核申请。
   */
  @Override
  @Transactional
  public UserRoleResult replace(SessionUser actor, long userId, List<Long> roleIds) {
    rules.lockChanges();
    User user = lockTargets(actor, List.of(userId)).getFirst();
    RoleHierarchy hierarchy = roles.loadHierarchy();
    RoleAssignmentChange change =
        user.replaceBusinessRoles(hierarchy.requireBusinessRoles(roleIds), hierarchy);
    if (!change.isEmpty()) {
      users.save(user);
      validateConstraints(actor, true);
      List<String> detail = new ArrayList<>();
      if (!change.added().isEmpty()) detail.add("分配角色 ID " + change.added());
      if (!change.removed().isEmpty()) detail.add("撤销角色 ID " + change.removed());
      recorder.recordUserScope(
          actor, "修改用户授权", String.join("，", detail),
          List.of(new UserTarget(user.getId(), user.getName(), user.getDepartmentId())));
    }
    settlePendingRequests(List.of(userId));
    return new UserRoleResult(userId, roleIds.stream().sorted().toList());
  }

  /**
   * 批量分配或撤销：先校验全部用户都在管理范围内，再整批保存。
   *
   * <p>只保存角色实际发生变化的用户，并只为这些用户写操作记录和结算申请。
   */
  @Override
  @Transactional
  public BatchRoleResult batch(SessionUser actor, ChangeUserRolesCommand request) {
    boolean grant = "GRANT".equals(request.action());
    List<Long> userIds = request.userIds();
    List<Long> roleIds = request.roleIds();
    rules.lockChanges();
    List<User> targets = lockTargets(actor, userIds);
    RoleHierarchy hierarchy = roles.loadHierarchy();
    Set<Long> selected = hierarchy.requireBusinessRoles(roleIds);
    List<User> affected = new ArrayList<>();
    for (User user : targets) {
      RoleAssignmentChange change =
          grant
              ? user.grantBusinessRoles(selected)
              : user.revokeBusinessRoles(selected);
      if (!change.isEmpty()) {
        users.save(user);
        affected.add(user);
      }
    }
    if (!affected.isEmpty()) {
      validateConstraints(actor, true);
      recorder.recordUserScope(
          actor,
          grant ? "批量分配角色" : "批量撤销角色",
          "所选角色："
              + String.join(
                  "、", selected.stream().map(hierarchy::nameOf).sorted().toList()),
          affected.stream().map(user -> new UserTarget(user.getId(), user.getName(), user.getDepartmentId())).toList());
    }
    settlePendingRequests(affected.stream().map(User::getId).toList());
    return new BatchRoleResult(request.action(), affected.size());
  }

  /**
   * 加行锁读取目标用户，并校验操作者是管理员、用户全部存在且都在管理范围内。
   *
   * @return 按 ID 排序的目标用户
   */
  private List<User> lockTargets(SessionUser actor, List<Long> userIds) {
    actor.requireAdministrator();
    List<User> targets = users.findOrganizationUsersForUpdate(userIds);
    if (targets.size() != userIds.size())
      throw new ManagementFailure(NOT_FOUND, "所选用户中有用户不存在。");
    departments.loadTree().ensureCovers(actor, targets);
    return targets;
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
