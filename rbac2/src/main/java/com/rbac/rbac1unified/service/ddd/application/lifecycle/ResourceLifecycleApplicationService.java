package com.rbac.rbac1unified.service.ddd.application.lifecycle;

import com.rbac.rbac1unified.service.ddd.application.auth.Operator;
import com.rbac.rbac1unified.service.ddd.application.auth.SessionStore;
import com.rbac.rbac1unified.service.ddd.application.constraint.ConstraintApplicationService;
import com.rbac.rbac1unified.service.ddd.application.shared.OperationRecorder;
import com.rbac.rbac1unified.service.ddd.application.shared.OperationTarget;
import com.rbac.rbac1unified.service.ddd.domain.api.ApiRepository;
import com.rbac.rbac1unified.service.ddd.domain.app.BusinessApplication;
import com.rbac.rbac1unified.service.ddd.domain.app.BusinessApplicationRepository;
import com.rbac.rbac1unified.service.ddd.domain.department.DepartmentRepository;
import com.rbac.rbac1unified.service.ddd.domain.permission.PermissionDefinition;
import com.rbac.rbac1unified.service.ddd.domain.permission.PermissionRepository;
import com.rbac.rbac1unified.service.ddd.domain.shared.DomainException;
import com.rbac.rbac1unified.service.ddd.domain.user.User;
import com.rbac.rbac1unified.service.ddd.domain.user.UserRepository;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 编排资源删除，先检查跨聚合引用，再清理应用目录并记录审计。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class ResourceLifecycleApplicationService {
  private final ConstraintApplicationService constraints;
  private final UserRepository users;
  private final DepartmentRepository departments;
  private final BusinessApplicationRepository applications;
  private final PermissionRepository permissions;
  private final ApiRepository apis;
  private final ResourceReferences references;
  private final SessionStore sessions;
  private final OperationRecorder recorder;

  /** 删除用户保留已处理申请和审计快照。 */
  @Transactional
  public void deleteUser(Operator actor, long id) {
    actor.requireAdministrator();
    constraints.lockChanges();
    User user = users.findOrganizationUsersForUpdate(List.of(id)).stream().findFirst()
        .orElseThrow(() -> notFound("用户不存在。"));
    actor.requireManagedDepartment(departments.loadTree(), user.getDepartmentId());
    if (references.userReferenced(id)) {
      throw conflict("用户仍关联角色或待审核申请。");
    }
    user.disableForDeletion();
    users.delete(user);
    sessions.revokeAllOf(id);
    recorder.recordUserScope(actor, "删除用户", "已从组织和授权查询中移除。", List.of(OperationTarget.user(user)));
  }

  /** 删除接入应用及其无人引用的目录。 */
  @Transactional
  public void deleteApplication(Operator actor, long id) {
    actor.requireTotalAdmin();
    constraints.lockChanges();
    BusinessApplication app = applications.findById(id).orElseThrow(() -> notFound("应用不存在。"));
    app.ensureDeletable();
    List<PermissionDefinition> entries = permissions.findByApplication(id);
    requireUnreferenced(entries.stream().map(PermissionDefinition::getId).toList());
    entries.stream().sorted(Comparator.comparing(permission -> permission.getParentId() == null))
        .forEach(permissions::delete);
    apis.findByApplication(id).forEach(apis::delete);
    applications.delete(app);
    recorder.recordGlobal(actor, "删除应用", app.getName(), OperationTarget.application(app));
  }

  /** 删除权限及其接口关联，菜单必须先移除下级按钮。 */
  @Transactional
  public void deletePermission(Operator actor, long appId, long id) {
    actor.requireTotalAdmin();
    constraints.lockChanges();
    PermissionDefinition permission = permissions.findInApplication(appId, id)
        .orElseThrow(() -> notFound("权限不存在。"));
    permission.requireEditable();
    if (permissions.findByApplication(appId).stream().anyMatch(entry -> Long.valueOf(id).equals(entry.getParentId()))) {
      throw conflict("菜单仍包含按钮权限。");
    }
    requireUnreferenced(List.of(id));
    permissions.delete(permission);
    recorder.recordGlobal(actor, "删除权限", permission.getName(), OperationTarget.permission(permission));
  }

  private void requireUnreferenced(Collection<Long> ids) {
    if (references.permissionsReferenced(ids)) {
      throw conflict("权限仍被角色、约束规则或申请记录引用。");
    }
  }

  private DomainException notFound(String message) {
    return new DomainException(DomainException.Reason.NOT_FOUND, message);
  }

  private DomainException conflict(String message) {
    return new DomainException(DomainException.Reason.REFERENCE_CONFLICT, message);
  }
}
