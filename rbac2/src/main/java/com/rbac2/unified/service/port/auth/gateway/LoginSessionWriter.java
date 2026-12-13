package com.rbac2.unified.service.port.auth.gateway;

import java.time.Instant;

/** 将新签发令牌登记为服务端会话。 */
public interface LoginSessionWriter {
  /** 保存与 JWT 有效期一致的会话，仅持久化令牌摘要。 */
  void open(String token, long userId, Instant expiresAt);
}
