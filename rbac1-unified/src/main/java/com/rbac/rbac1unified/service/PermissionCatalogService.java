package com.rbac.rbac1unified.service;

import com.rbac.rbac1unified.vo.PermissionCatalogVO;

/** PermissionCatalogService 的共用用例契约，由结构化和 DDD 实现分别提供。 */
public interface PermissionCatalogService {
  /**
   * 返回完整的权限目录。目录是完整结构，不分页。
   *
   * @param actor 当前操作人，必须是总管理员或部门管理员
   * @return 按应用 ID 排序的应用及其权限
   */
  PermissionCatalogVO catalog(SessionUser actor);
}
