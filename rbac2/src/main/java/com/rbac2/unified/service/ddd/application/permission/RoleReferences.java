package com.rbac2.unified.service.ddd.application.permission;

import com.rbac2.unified.service.ddd.domain.role.RoleHierarchy;
import com.rbac2.unified.service.port.shared.result.RoleRefResult;
import java.util.Collection;
import java.util.List;

/** 按继承图将角色标识转换为共享的角色引用。 */
public final class RoleReferences {
  private RoleReferences() {}

  /**
   * 把角色 ID 转换为按 ID 升序排列的角色引用，名称取自当前继承图。
   *
   * @param hierarchy 当前角色继承图
   * @param ids 已存在的角色 ID
   * @return 按 ID 升序排列的角色引用
   */
  public static List<RoleRefResult> listOf(RoleHierarchy hierarchy, Collection<Long> ids) {
    return ids.stream().sorted().map(id -> new RoleRefResult(id, hierarchy.nameOf(id))).toList();
  }
}
