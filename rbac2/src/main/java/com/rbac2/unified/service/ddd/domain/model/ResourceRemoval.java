package com.rbac2.unified.service.ddd.domain.model;

import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.List;

/** 资源移除前的引用限制，引用情况由应用服务在授权写事务内读取。 */
public final class ResourceRemoval {
  private ResourceRemoval() {}

  /** 保留仍有关联角色或未处理申请的账号。 */
  public static void requireUnreferencedUser(boolean referenced) {
    if (referenced) throw conflict("用户仍关联角色或待审核申请。");
  }

  /** 单独移除菜单前必须先移除其按钮。 */
  public static void requireLeaf(long id, List<PermissionDefinition> permissions) {
    if (permissions.stream().anyMatch(entry -> Long.valueOf(id).equals(entry.getParentId()))) {
      throw conflict("菜单仍包含按钮权限。");
    }
  }

  /** 删除应用和单项权限适用相同的引用限制。 */
  public static void requireUnreferencedPermissions(boolean referenced) {
    if (referenced) throw conflict("权限仍被角色、约束规则或申请记录引用。");
  }

  private static ManagementFailure conflict(String message) {
    return new ManagementFailure(ManagementFailure.Reason.REFERENCE_CONFLICT, message);
  }
}
