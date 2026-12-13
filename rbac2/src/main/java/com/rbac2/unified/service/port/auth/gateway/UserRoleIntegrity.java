package com.rbac2.unified.service.port.auth.gateway;

import java.util.Collection;

/** 验证用户的直接角色集合，合法写入后维护签名。 */
public interface UserRoleIntegrity<T> {
  /** 读取并验证当前直接角色。 */
  void verifyUser(T user);

  /** 验证已加载的角色集合。 */
  void verifyUser(T user, Collection<Long> ids);

  /** 根据持久化的最新关联重签。 */
  void signUser(T user);
}
