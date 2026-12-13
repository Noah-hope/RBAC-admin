package com.rbac2.unified.service.port.permission;

import com.rbac2.unified.service.port.permission.result.AuthorizationResult.UserDetails;
import com.rbac2.unified.service.shared.SessionUser;

/** 管理范围内用户授权明细的查询端口。 */
public interface AuthorizationQueryUseCase {
  /**
   * 查询管理范围内用户的授权明细。
   *
   * @param actor 当前操作人
   * @param userId 目标用户 ID
   * @return 用户信息、角色与权限来源
   */
  UserDetails user(SessionUser actor, long userId);
}
