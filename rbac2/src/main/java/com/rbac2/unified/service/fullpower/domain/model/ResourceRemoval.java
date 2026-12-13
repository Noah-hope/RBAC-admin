package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.OUTSIDE_MANAGEMENT_SCOPE;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.REFERENCE_CONFLICT;

import com.rbac2.unified.service.fullpower.domain.collaboration.ResourceRemovalDependencies;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.UserTarget;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;

/** 保护仍有业务引用的资源，成功退出时保留历史记录。 */
@RequiredArgsConstructor
public final class ResourceRemoval {
  private final ResourceRemovalDependencies dependencies;

  /** 退出组织前检查部门范围、角色和进行中的申请。 */
  public void removeUser(SessionUser actor, long id) {
    dependencies.constraints().lockChanges();
    Set<Long> departments = actor.totalAdmin() ? null : dependencies.directory().managedDepartmentIds(actor);
    User user = dependencies.repository().lockUser(id).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "用户不存在。"));
    if (departments != null && !departments.contains(user.departmentId())) {
      throw new ManagementFailure(OUTSIDE_MANAGEMENT_SCOPE, "请选择本部门或下级部门内的对象。");
    }
    if (dependencies.repository().userReferenced(id)) {
      throw new ManagementFailure(REFERENCE_CONFLICT, "用户仍关联角色或待审核申请。");
    }
    dependencies.repository().removeUser(id);
    dependencies.audit().recordUserScope(actor, "删除用户", "已从组织和授权查询中移除。",
        List.of(new UserTarget(id, user.name(), user.departmentId())));
  }

  /** 删除应用前校验整个权限目录不再被引用。 */
  public void removeApplication(SessionUser actor, long id) {
    actor.requireTotalAdmin();
    dependencies.constraints().lockChanges();
    App app = dependencies.repository().findApp(id).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "应用不存在。"));
    if ("permission-center".equals(app.code())) {
      throw new ManagementFailure(FORBIDDEN, "权限中心应用不可删除。");
    }
    List<Permission> catalog = dependencies.repository().permissions(id);
    requireUnreferenced(catalog.stream().map(Permission::id).toList());
    dependencies.repository().removeApp(id, catalog);
    dependencies.audit().recordGlobal(actor, "删除应用", app.name(), new Target("APPLICATION", id, app.name()));
  }

  /** 删除普通权限前检查其子菜单和其他业务引用。 */
  public void removePermission(SessionUser actor, long app, long id) {
    actor.requireTotalAdmin();
    dependencies.constraints().lockChanges();
    List<Permission> catalog = dependencies.repository().permissions(app);
    Permission permission = catalog.stream().filter(item -> item.id() == id).findFirst()
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "权限不存在。"));
    if ("LOGIN".equals(permission.type())) {
      throw new ManagementFailure(FORBIDDEN, "登录权限随应用管理。");
    }
    if (catalog.stream().anyMatch(item -> Long.valueOf(id).equals(item.parentId()))) {
      throw new ManagementFailure(REFERENCE_CONFLICT, "菜单仍包含按钮权限。");
    }
    requireUnreferenced(List.of(id));
    dependencies.repository().removePermission(id);
    dependencies.audit().recordGlobal(actor, "删除权限", permission.name(), new Target("PERMISSION", id, permission.name()));
  }

  private void requireUnreferenced(List<Long> ids) {
    if (dependencies.repository().permissionsReferenced(ids)) {
      throw new ManagementFailure(REFERENCE_CONFLICT, "权限仍被角色、约束规则或申请记录引用。");
    }
  }

  /** 部门内的用户。 */
  public record User(long id, String name, Long departmentId) {}

  /** 接入应用。 */
  public record App(long id, String code, String name) {}

  /** 应用目录权限。 */
  public record Permission(long id, String name, String type, Long parentId) {}
}
