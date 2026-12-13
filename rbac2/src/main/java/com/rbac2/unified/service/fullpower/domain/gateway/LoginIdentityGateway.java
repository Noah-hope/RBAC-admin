package com.rbac2.unified.service.fullpower.domain.gateway;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** 密码校验、摘要升级及令牌签发所用的协作端口。 */
public interface LoginIdentityGateway {
  /** 校验密码与已保存摘要是否匹配。 */
  boolean matches(String password, String digest);

  /** 对已校验且需升级的旧摘要返回新摘要。 */
  Optional<String> upgradedDigest(String verifiedPassword, String digest);

  /** 签发指定受众的令牌，并登记同一有效期的服务端会话。 */
  String openSession(long userId, List<String> audience, Instant expiresAt);
}
