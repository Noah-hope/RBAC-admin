package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.CONFLICT;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;

import com.rbac2.unified.service.fullpower.domain.model.PermissionRequest.Group;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** 以同一套规则生成可申请目录并校验提交目标。 */
public final class RequestCatalog {

  private final boolean administrator;

  private RequestCatalog(boolean administrator) {
    this.administrator = administrator;
  }

  /** 根据申请人的管理员身份创建申请目录。 */
  public static RequestCatalog of(boolean administrator) {
    return new RequestCatalog(administrator);
  }

  /** 按菜单分组，已持有菜单时只列出尚未持有的按钮。 */
  public List<Group> groups(Collection<Permission> permissions, Set<Long> owned) {
    List<Permission> available = permissions.stream()
        .filter(Permission::available).filter(item -> eligible(item))
        .sorted(Comparator.comparingLong(Permission::id)).toList();
    return available.stream().filter(menu -> menu.parentId() == null).map(menu -> {
      List<Permission> choices = owned.contains(menu.id())
          ? available.stream().filter(item -> item.applicationId() == menu.applicationId() && Objects.equals(menu.id(), item.parentId())
              && !owned.contains(item.id())).toList()
          : List.of(menu);
      return new Group(menu, choices);
    }).filter(group -> !group.choices().isEmpty()).toList();
  }

  /** 固定管理职责不可由权限申请转授。 */
  private boolean eligible(Permission permission) {
    return !"permission-center".equals(permission.applicationCode()) || administrator
        && Set.of("user", "assignment", "audit").contains(permission.code().split(":", 2)[0]);
  }

  /** 检查申请前提，包括菜单依赖和重复待审核申请。 */
  public void requireSubmittable(Permission target, Set<Long> owned, boolean pending) {
    if (!target.available()) {
      throw new ManagementFailure(FORBIDDEN, "应用或权限已不可用。");
    }
    if (!eligible(target)) {
      throw new ManagementFailure(FORBIDDEN, "该权限属于固定管理员职责，不能通过业务角色申请。");
    }
    if (owned.contains(target.id()) || target.parentId() != null && !owned.contains(target.parentId()) || pending) {
      throw new ManagementFailure(CONFLICT, "已拥有、已有待审核申请，或尚未获得所属菜单。");
    }
  }
}
