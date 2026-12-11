package com.rbac2.unified.service.port.lifecycle;

import com.rbac2.unified.service.port.role.result.RoleDetailsResult;
import com.rbac2.unified.service.shared.SessionUser;

/** 管理 RBAC2 新增的资源删除与角色启停操作。 */
public interface ResourceLifecycleUseCase {
  void deleteUser(SessionUser actor, long id);
  void deleteApplication(SessionUser actor, long id);
  void deletePermission(SessionUser actor, long appId, long id);
  RoleDetailsResult changeRoleStatus(SessionUser actor, long id, String status);
}
