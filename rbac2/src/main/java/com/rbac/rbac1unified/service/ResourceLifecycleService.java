package com.rbac.rbac1unified.service;

import com.rbac.rbac1unified.vo.RoleDetailsVO;

/** 管理 RBAC2 新增的资源删除与角色启停操作。 */
public interface ResourceLifecycleService {
  void deleteUser(SessionUser actor, long id);
  void deleteApplication(SessionUser actor, long id);
  void deletePermission(SessionUser actor, long appId, long id);
  RoleDetailsVO changeRoleStatus(SessionUser actor, long id, String status);
}
