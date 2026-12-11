package com.rbac2.unified.service.structured.lifecycle;

import com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication;
import com.rbac2.unified.infrastructure.persistence.entity.OperationLogTarget;
import com.rbac2.unified.infrastructure.persistence.entity.Permission;
import com.rbac2.unified.infrastructure.persistence.entity.Role;
import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.mapper.ApiMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ApiPermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.PermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ResourceReferenceMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.SessionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.security.DataProtection;
import com.rbac2.unified.service.port.lifecycle.ResourceLifecycleUseCase;
import com.rbac2.unified.service.port.role.result.RoleDetailsResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import com.rbac2.unified.service.structured.audit.StructuredOperationLogService;
import com.rbac2.unified.service.structured.constraint.StructuredConstraintService;
import com.rbac2.unified.service.structured.department.StructuredDepartmentService;
import com.rbac2.unified.service.structured.role.StructuredRoleService;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication.PERMISSION_CENTER;
import static com.rbac2.unified.infrastructure.persistence.entity.UserAccount.DISABLED;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.REFERENCE_CONFLICT;
import static com.rbac2.unified.service.structured.department.StructuredDepartmentService.requireTotalAdmin;

/** 删除资源时检查引用，状态变化按保存后的授权结果校验。 */
@Service
@Profile("structured")
@RequiredArgsConstructor
public class StructuredResourceLifecycleService implements ResourceLifecycleUseCase {
  private final UserMapper users;
  private final SessionMapper sessions;
  private final ApplicationMapper applications;
  private final RoleMapper roles;
  private final PermissionMapper permissions;
  private final ApiMapper apis;
  private final ApiPermissionMapper links;
  private final ResourceReferenceMapper references;
  private final StructuredConstraintService constraints;
  private final StructuredDepartmentService departments;
  private final StructuredRoleService roleService;
  private final StructuredOperationLogService logs;
  private final DataProtection protection;

  /** 使用删除标记保留已处理申请和日志中的用户身份。 */
  @Override
  @Transactional
  public void deleteUser(SessionUser actor, long id) {
    constraints.lockForChange();
    UserAccount user = users.findOrganizationUsersForUpdate(List.of(id)).stream().findFirst()
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "用户不存在。"));
    departments.requireManagedDepartment(actor, user.getDepartmentId());
    protection.name(user);
    if (references.userReferenced(id)) {
      throw new ManagementFailure(REFERENCE_CONFLICT, "用户仍关联角色或待审核申请。");
    }
    user.setDeletedAt(LocalDateTime.now(ZoneOffset.UTC).withNano(0));
    user.setStatus(DISABLED);
    protection.signProfile(user);
    sessions.revokeAllForUser(id);
    logs.recordUserChange(actor, "删除用户", "已从组织和授权查询中移除。", user, user.getDepartmentId());
  }

  /** 先解除关联，再删除应用登记，保留历史审计。 */
  @Override
  @Transactional
  public void deleteApplication(SessionUser actor, long id) {
    requireTotalAdmin(actor);
    constraints.lockForChange();
    BusinessApplication application = applications.findById(id)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "应用不存在。"));
    if (PERMISSION_CENTER.equals(application.getCode())) {
      throw new ManagementFailure(FORBIDDEN, "权限中心应用不可删除。");
    }
    List<Permission> entries = permissions.findByApplicationIdOrderByIdAsc(id);
    List<Long> ids = entries.stream().map(Permission::getId).toList();
    requireUnreferenced(ids);
    if (!ids.isEmpty()) {
      links.deleteAll(links.findByPermissionIdIn(ids));
      permissions.deleteAll(entries.stream().filter(permission -> permission.getParentId() != null).toList());
      permissions.deleteAll(entries.stream().filter(permission -> permission.getParentId() == null).toList());
    }
    apis.deleteAll(apis.findByApplicationId(id));
    references.removeRoleCodes(id);
    applications.delete(application);
    logs.recordGlobalChange(actor, "删除应用", application.getName(), OperationLogTarget.APPLICATION,
        id, application.getName());
  }

  /** 删除权限只删除该权限的接口关联。 */
  @Override
  @Transactional
  public void deletePermission(SessionUser actor, long appId, long id) {
    requireTotalAdmin(actor);
    constraints.lockForChange();
    Permission permission = permissions.findByIdAndApplicationId(id, appId)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "权限不存在。"));
    if (Permission.LOGIN.equals(permission.getType())) {
      throw new ManagementFailure(FORBIDDEN, "登录权限随应用管理。");
    }
    if (permissions.findByApplicationIdOrderByIdAsc(appId).stream()
        .anyMatch(entry -> Long.valueOf(id).equals(entry.getParentId()))) {
      throw new ManagementFailure(REFERENCE_CONFLICT, "菜单仍包含按钮权限。");
    }
    requireUnreferenced(List.of(id));
    links.deleteAll(links.findByPermissionId(id));
    permissions.delete(permission);
    logs.recordGlobalChange(actor, "删除权限", permission.getName(), OperationLogTarget.PERMISSION,
        id, permission.getName());
  }

  /** 角色启停保留授权关系，约束冲突时回滚。 */
  @Override
  @Transactional
  public RoleDetailsResult changeRoleStatus(SessionUser actor, long id, String status) {
    requireTotalAdmin(actor);
    constraints.lockForChange();
    Role role = roles.findById(id).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "角色不存在。"));
    if (!Role.BUSINESS.equals(role.getRoleType())) {
      throw new ManagementFailure(FORBIDDEN, "预置管理角色不可停用。");
    }
    if (!role.getStatus().equals(status)) {
      role.setStatus(status);
      constraints.validate(actor);
      logs.recordGlobalChange(actor, "修改角色状态", status, OperationLogTarget.ROLE, id, role.getName());
    }
    return roleService.get(actor, id);
  }

  private void requireUnreferenced(List<Long> ids) {
    if (references.permissionsReferenced(ids)) {
      throw new ManagementFailure(REFERENCE_CONFLICT, "权限仍被角色、约束规则或申请记录引用。");
    }
  }
}
