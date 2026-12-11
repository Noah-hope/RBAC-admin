package com.rbac2.unified.service.fullpower.application.user;

import com.rbac2.unified.service.fullpower.application.constraint.AuthorizationConstraintChecks;
import com.rbac2.unified.service.fullpower.application.department.DepartmentCatalogService;
import com.rbac2.unified.service.fullpower.application.request.FullPowerPermissionRequestSettlement;
import com.rbac2.unified.service.fullpower.domain.user.UserRoleAssignments;
import com.rbac2.unified.service.fullpower.domain.user.UserRoleAssignments.Batch;
import com.rbac2.unified.service.fullpower.domain.user.UserRoleAssignments.Change;
import com.rbac2.unified.service.fullpower.domain.user.UserRoleRepository;
import com.rbac2.unified.service.fullpower.domain.user.UserRoleRepository.User;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.UserTarget;
import com.rbac2.unified.service.port.user.UserAuthorizationUseCase;
import com.rbac2.unified.service.port.user.command.ChangeUserRolesCommand;
import com.rbac2.unified.service.port.user.result.BatchRoleResult;
import com.rbac2.unified.service.port.user.result.UserRoleResult;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 用户业务角色变更的事务入口。 */
@Service
@Primary
@Profile("fullpower")
@RequiredArgsConstructor
public class FullPowerUserAuthorizationService implements UserAuthorizationUseCase {
  private final UserRoleRepository repository;
  private final DepartmentCatalogService departments;
  private final AuthorizationConstraintChecks constraints;
  private final FullPowerPermissionRequestSettlement requests;
  private final OperationLogWriter audit;

  /** 替换角色后验证生效状态，成功时与审计和申请结算一起提交。 */
  @Override
  @Transactional
  public UserRoleResult replace(SessionUser actor, long userId, List<Long> roleIds) {
    constraints.lockChanges();
    Set<Long> scope = scope(actor);
    Change change = new UserRoleAssignments(repository).replace(userId, Set.copyOf(roleIds), scope);
    if (!change.selected().equals(change.user().roles())) {
      constraints.validateAssignments(scope);
      List<String> detail = new ArrayList<>();
      if (!change.added().isEmpty()) {
        detail.add("分配角色 ID " + change.added());
      }
      if (!change.removed().isEmpty()) {
        detail.add("撤销角色 ID " + change.removed());
      }
      audit.recordUserScope(actor, "修改用户授权", String.join("，", detail), List.of(target(change.user())));
    }
    requests.settle(List.of(userId));
    return new UserRoleResult(userId, roleIds.stream().sorted().toList());
  }

  /** 批量操作只在全部用户均满足约束时提交。 */
  @Override
  @Transactional
  public BatchRoleResult batch(SessionUser actor, ChangeUserRolesCommand input) {
    constraints.lockChanges();
    Set<Long> scope = scope(actor);
    boolean grant = "GRANT".equals(input.action());
    Batch batch = new UserRoleAssignments(repository).batch(input.userIds(), Set.copyOf(input.roleIds()), scope, grant);
    if (!batch.changes().isEmpty()) {
      constraints.validateAssignments(scope);
      audit.recordUserScope(actor, grant ? "批量分配角色" : "批量撤销角色",
          "所选角色：" + String.join("、", batch.roles().stream().map(UserRoleRepository.Role::name).sorted().toList()),
          batch.changes().stream().map(Change::user).map(this::target).toList());
      requests.settle(batch.changes().stream().map(change -> change.user().id()).toList());
    }
    return new BatchRoleResult(input.action(), batch.changes().size());
  }

  private Set<Long> scope(SessionUser actor) {
    return "TOTAL_ADMIN".equals(actor.managementRole()) ? null : departments.directory().managedDepartmentIds(actor);
  }

  private UserTarget target(User user) {
    return new UserTarget(user.id(), user.name(), user.departmentId());
  }
}
