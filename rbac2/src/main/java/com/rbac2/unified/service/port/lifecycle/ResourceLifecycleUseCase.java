package com.rbac2.unified.service.port.lifecycle;

import com.rbac2.unified.service.port.role.result.RoleDetailsResult;
import com.rbac2.unified.service.shared.SessionUser;

/** 定义用户、应用和权限删除及业务角色启停的用例。 */
public interface ResourceLifecycleUseCase {
  /**
   * 删除指定用户并撤销其会话。
   *
   * @param actor 当前操作人
   * @param id 用户 ID
   */
  void deleteUser(SessionUser actor, long id);

  /**
   * 删除满足移除条件的应用。
   *
   * @param actor 当前操作人
   * @param id 应用 ID
   */
  void deleteApplication(SessionUser actor, long id);

  /**
   * 删除指定应用中满足移除条件的权限。
   *
   * @param actor 当前操作人
   * @param appId 应用 ID
   * @param id 权限 ID
   */
  void deletePermission(SessionUser actor, long appId, long id);

  /**
   * 在满足授权约束时启用或停用业务角色。
   *
   * @param actor 当前操作人
   * @param id 角色 ID
   * @param status 目标状态
   * @return 状态变更后的角色详情
   */
  RoleDetailsResult changeRoleStatus(SessionUser actor, long id, String status);
}
