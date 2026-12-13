package com.rbac2.unified.service.fullpower.domain.lifecycle;

import com.rbac2.unified.service.fullpower.domain.lifecycle.ResourceRemovalRepository.App;
import com.rbac2.unified.service.fullpower.domain.lifecycle.ResourceRemovalRepository.Permission;
import com.rbac2.unified.service.fullpower.domain.lifecycle.ResourceRemovalRepository.User;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.OUTSIDE_MANAGEMENT_SCOPE;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.REFERENCE_CONFLICT;

/** 保护仍有业务引用的资源，成功退出时保留历史记录。 */
@RequiredArgsConstructor
public final class ResourceRemoval {
  private final ResourceRemovalRepository repository;

  /** 退出组织前检查部门范围、角色和进行中的申请。 */
  public User removeUser(long id, Set<Long> departments) {
    User user = repository.lockUser(id).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "用户不存在。"));
    if (departments != null && !departments.contains(user.departmentId())) {
      throw new ManagementFailure(OUTSIDE_MANAGEMENT_SCOPE, "请选择本部门或下级部门内的对象。");
    }
    if (repository.userReferenced(id)) {
      throw new ManagementFailure(REFERENCE_CONFLICT, "用户仍关联角色或待审核申请。");
    }
    repository.removeUser(id);
    return user;
  }

  /** 删除应用前校验整个权限目录不再被引用。 */
  public App removeApplication(long id) {
    App app = repository.findApp(id).orElseThrow(() -> new ManagementFailure(NOT_FOUND, "应用不存在。"));
    if ("permission-center".equals(app.code())) {
      throw new ManagementFailure(FORBIDDEN, "权限中心应用不可删除。");
    }
    List<Permission> catalog = repository.permissions(id);
    requireUnreferenced(catalog.stream().map(Permission::id).toList());
    repository.removeApp(id, catalog);
    return app;
  }

  /** 删除普通权限前检查其子菜单和其他业务引用。 */
  public Permission removePermission(long app, long id) {
    List<Permission> catalog = repository.permissions(app);
    Permission permission = catalog.stream().filter(item -> item.id() == id).findFirst()
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "权限不存在。"));
    if ("LOGIN".equals(permission.type())) {
      throw new ManagementFailure(FORBIDDEN, "登录权限随应用管理。");
    }
    if (catalog.stream().anyMatch(item -> Long.valueOf(id).equals(item.parentId()))) {
      throw new ManagementFailure(REFERENCE_CONFLICT, "菜单仍包含按钮权限。");
    }
    requireUnreferenced(List.of(id));
    repository.removePermission(id);
    return permission;
  }

  private void requireUnreferenced(List<Long> ids) {
    if (repository.permissionsReferenced(ids)) {
      throw new ManagementFailure(REFERENCE_CONFLICT, "权限仍被角色、约束规则或申请记录引用。");
    }
  }
}
