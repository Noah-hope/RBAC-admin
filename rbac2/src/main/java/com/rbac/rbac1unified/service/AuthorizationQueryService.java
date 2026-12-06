package com.rbac.rbac1unified.service;

import com.rbac.rbac1unified.vo.AuthorizationVO.UserDetails;

/** 管理范围内用户授权明细的查询端口。 */
public interface AuthorizationQueryService {
  UserDetails user(SessionUser actor, long userId);
}
