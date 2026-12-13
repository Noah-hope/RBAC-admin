package com.rbac2.unified.service.fullpower.application.user;

import com.rbac2.unified.service.fullpower.domain.user.UserRoleAssignments.Batch;
import com.rbac2.unified.service.fullpower.domain.user.UserRoleAssignments.Change;
import com.rbac2.unified.service.fullpower.domain.user.UserRoleRepository.User;
import com.rbac2.unified.service.fullpower.domain.user.UserRoleRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.UserTarget;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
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
  private final UserManagementCatalogService catalog;
  private final OperationLogWriter audit;

  /** 替换角色后验证生效状态，成功时与审计和申请结算一起提交。 */
  @Override
  @Transactional
  public UserRoleResult replace(SessionUser actor, long userId, List<Long> roleIds) {
    Change change = catalog.assignments().replace(actor, userId, Set.copyOf(roleIds));
    if (!change.selected().equals(change.user().roles())) {
      List<String> detail = new ArrayList<>();
      if (!change.added().isEmpty()) {
        detail.add("分配角色 ID " + change.added());
      }
      if (!change.removed().isEmpty()) {
        detail.add("撤销角色 ID " + change.removed());
      }
      audit.recordUserScope(actor, "修改用户授权", String.join("，", detail), List.of(target(change.user())));
    }
    return new UserRoleResult(userId, roleIds.stream().sorted().toList());
  }

  /** 批量操作只在全部用户均满足约束时提交。 */
  @Override
  @Transactional
  public BatchRoleResult batch(SessionUser actor, ChangeUserRolesCommand input) {
    boolean grant = "GRANT".equals(input.action());
    Batch batch = catalog.assignments().batch(actor, input.userIds(), Set.copyOf(input.roleIds()), grant);
    if (!batch.changes().isEmpty()) {
      audit.recordUserScope(actor, grant ? "批量分配角色" : "批量撤销角色",
          "所选角色：" + String.join("、", batch.roles().stream().map(UserRoleRepository.Role::name).sorted().toList()),
          batch.changes().stream().map(Change::user).map(this::target).toList());
    }
    return new BatchRoleResult(input.action(), batch.changes().size());
  }

  private UserTarget target(User user) {
    return new UserTarget(user.id(), user.name(), user.departmentId());
  }
}
