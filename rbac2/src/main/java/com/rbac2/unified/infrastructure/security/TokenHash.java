package com.rbac2.unified.infrastructure.security;

import com.rbac2.unified.service.port.auth.gateway.TokenDigest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import org.springframework.stereotype.Component;

/** 令牌摘要：会话表只保存访问令牌的 SHA-256 摘要。 */
@Component
public final class TokenHash implements TokenDigest {

  /** 为会话查询和撤销提供相同的摘要算法。 */
  @Override
  public byte[] digest(String token) {
    return sha256(token);
  }

  /**
   * 计算令牌的 SHA-256 摘要。
   *
   * @param token 访问令牌原文
   * @return 32 字节摘要
   */
  public static byte[] sha256(String token) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is unavailable", e);
    }
  }
}
