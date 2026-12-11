package com.rbac2.unified.service.fullpower.domain.auth;

import com.rbac2.unified.service.fullpower.domain.auth.LoginAccount.Credentials;
import java.util.List;
import java.util.Optional;

/** 登录账号所需的凭据和授权关系端口。 */
public interface LoginAccountRepository {
  /** 查找未删除账号的凭据。 */
  Optional<Credentials> findByUsername(String username);

  /** 校验账号资料和直接角色的完整性后，返回直接角色 ID。 */
  List<Long> verifiedRoleIds(long userId);

  /** 替换已验证的旧密码摘要，同时更新账号资料签名。 */
  void upgradePassword(long userId, String digest);
}
