package com.rbac2.unified.service.port.permission;

import com.rbac2.unified.service.port.permission.result.AuthorizationResult.UserDetails;
import com.rbac2.unified.service.shared.SessionUser;

/** 管理范围内用户授权明细的查询端口。 */
public interface AuthorizationQueryUseCase {
  UserDetails user(SessionUser actor, long userId);
}
