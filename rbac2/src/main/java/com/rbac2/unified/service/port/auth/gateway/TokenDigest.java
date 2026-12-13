package com.rbac2.unified.service.port.auth.gateway;

/** 将令牌转换为服务端会话检索键。 */
public interface TokenDigest {
  /** 计算与会话登记时相同的摘要。 */
  byte[] digest(String token);
}
