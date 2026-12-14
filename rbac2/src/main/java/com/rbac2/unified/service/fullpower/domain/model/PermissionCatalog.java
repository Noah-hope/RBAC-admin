package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;

import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 本次授权快照中的权限目录，负责权限存在性和菜单完整性。 */
public final class PermissionCatalog {

  private final Map<Long, Permission> entries;

  private PermissionCatalog(Map<Long, Permission> entries) {
    this.entries = entries;
  }

  /** 根据授权快照中的权限创建目录。 */
  public static PermissionCatalog of(Map<Long, Permission> entries) {
    return new PermissionCatalog(entries);
  }

  /** 角色只能配置已登记的权限。 */
  public void ensureAllExist(Set<Long> selected) {
    if (!entries.keySet().containsAll(selected)) {
      throw new ManagementFailure(INVALID_REQUEST, "选择的权限不存在。");
    }
  }

  /** 检查直接和继承权限合并后是否包含按钮所属菜单。 */
  public void ensureMenusIncluded(Set<Long> ids, String roleName) {
    for (long id : ids) {
      Permission permission = entries.get(id);
      if (permission.isButton() && !ids.contains(permission.parentId())) {
        throw new ManagementFailure(INVALID_REQUEST, "角色「" + roleName + "」的按钮「" + permission.name()
            + "」缺少所属菜单「" + entries.get(permission.parentId()).name() + "」。");
      }
    }
  }

  /** 只有管理员可读取配置目录。 */
  public static void requireAccess(SessionUser actor) {
    actor.requireAdministrator();
  }

  /** 应用及其登记的权限条目。 */
  public record Application(long id, String name, String code, List<Item> items) {}

  /** 配置目录中的权限基本资料。 */
  public record Item(long id, long applicationId, String name, String code, String type, Long parentId) {}
}
