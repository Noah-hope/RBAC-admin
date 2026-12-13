package com.rbac2.unified.service.port.auth.gateway;

import java.util.Map;

/** 发布接入系统需要的 JWT 验签公钥。 */
public interface SigningKeys {

  /** 返回用于验签的公开密钥集合。 */
  Map<String, Object> publicKeys();
}
