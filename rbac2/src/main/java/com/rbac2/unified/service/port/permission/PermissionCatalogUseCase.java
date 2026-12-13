package com.rbac2.unified.service.port.permission;

import com.rbac2.unified.service.port.permission.result.PermissionCatalogResult;
import com.rbac2.unified.service.shared.SessionUser;

/** 定义用于权限配置的目录查询。 */
public interface PermissionCatalogUseCase {
  /**
   * 返回完整的权限目录。目录是完整结构，不分页。
   *
   * @param actor 当前操作人，必须是总管理员或部门管理员
   * @return 按应用 ID 排序的应用及其权限
   */
  PermissionCatalogResult catalog(SessionUser actor);
}
