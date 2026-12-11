package com.rbac2.unified.service.fullpower.application.lifecycle;

import com.rbac2.unified.service.fullpower.application.constraint.AuthorizationConstraintChecks;
import com.rbac2.unified.service.fullpower.application.department.DepartmentCatalogService;
import com.rbac2.unified.service.fullpower.application.role.RoleViews;
import com.rbac2.unified.service.fullpower.domain.lifecycle.ResourceRemoval;
import com.rbac2.unified.service.fullpower.domain.lifecycle.ResourceRemovalRepository;
import com.rbac2.unified.service.fullpower.domain.lifecycle.ResourceRemovalRepository.App;
import com.rbac2.unified.service.fullpower.domain.lifecycle.ResourceRemovalRepository.Permission;
import com.rbac2.unified.service.fullpower.domain.lifecycle.ResourceRemovalRepository.User;
import com.rbac2.unified.service.fullpower.domain.role.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.State;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.UserTarget;
import com.rbac2.unified.service.port.lifecycle.ResourceLifecycleUseCase;
import com.rbac2.unified.service.port.role.result.RoleDetailsResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;

/** 资源删除、角色启停和成功审计的事务入口。 */
@Service
@Primary
@Profile("fullpower")
@RequiredArgsConstructor
public class FullPowerResourceLifecycleService implements ResourceLifecycleUseCase {
  private final ResourceRemovalRepository repository;
  private final DepartmentCatalogService departments;
  private final RoleRepository roles;
  private final AuthorizationConstraintChecks constraints;
  private final OperationLogWriter audit;

  /** 退出组织并记录事件发生时的部门。 */
  @Override
  @Transactional
  public void deleteUser(SessionUser actor, long id) {
    constraints.lockChanges();
    Set<Long> scope = total(actor) ? null : departments.directory().managedDepartmentIds(actor);
    User user = new ResourceRemoval(repository).removeUser(id, scope);
    audit.recordUserScope(actor, "删除用户", "已从组织和授权查询中移除。",
        List.of(new UserTarget(id, user.name(), user.departmentId())));
  }

  /** 删除无人引用的应用和目录。 */
  @Override
  @Transactional
  public void deleteApplication(SessionUser actor, long id) {
    requireTotal(actor);
    constraints.lockChanges();
    App app = new ResourceRemoval(repository).removeApplication(id);
    audit.recordGlobal(actor, "删除应用", app.name(), new Target("APPLICATION", id, app.name()));
  }

  /** 删除无人引用的权限。 */
  @Override
  @Transactional
  public void deletePermission(SessionUser actor, long appId, long id) {
    requireTotal(actor);
    constraints.lockChanges();
    Permission permission = new ResourceRemoval(repository).removePermission(appId, id);
    audit.recordGlobal(actor, "删除权限", permission.name(), new Target("PERMISSION", id, permission.name()));
  }

  /** 状态变更影响有效角色及权限，校验失败时回滚。 */
  @Override
  @Transactional
  public RoleDetailsResult changeRoleStatus(SessionUser actor, long id, String status) {
    requireTotal(actor);
    constraints.lockChanges();
    RoleHierarchy graph = new RoleHierarchy(roles.snapshot());
    State role = graph.require(id);
    if (!RoleHierarchy.BUSINESS.equals(role.type())) {
      throw new ManagementFailure(FORBIDDEN, "预置管理角色不可停用。");
    }
    if (!role.status().equals(status)) {
      roles.changeStatus(id, status);
      constraints.validateRoleConfiguration();
      audit.recordGlobal(actor, "修改角色状态", status, new Target("ROLE", id, role.name()));
      graph = new RoleHierarchy(roles.snapshot());
    }
    return new RoleViews(roles, graph).details(graph.require(id));
  }

  private boolean total(SessionUser actor) {
    return "TOTAL_ADMIN".equals(actor.managementRole());
  }

  private void requireTotal(SessionUser actor) {
    if (!total(actor)) {
      throw new ManagementFailure(FORBIDDEN, "当前操作仅限总管理员。");
    }
  }
}
