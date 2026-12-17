package com.rbac2.unified.service.port.auth;

import java.time.Instant;
import java.util.Objects;

/** 单应用 JWT 签发、验签与摘要计算端口。持久层只保存令牌摘要。 */
public interface TokenService {

  /** 为用户签发仅适用于目标应用的独立令牌，到期时间与登录会话一致。 */
  IssuedToken issueToken(Long userId, String applicationCode, Instant expiresAt);

  /** 验证签名、有效期及单应用受众格式，失败时抛出 UNAUTHENTICATED 业务异常。
   * 调用方仍须按令牌摘要检查会话是否有效，并从会话确定用户和应用。
   */
  void verifyToken(String rawToken);

  /** 计算与签发结果一致的 32 字节令牌摘要，用于定位会话。 */
  byte[] hashToken(String rawToken);

  /** 新签发的会话令牌对，toString 隐藏明文与摘要。 */
  record IssuedToken(
      String rawToken,
      byte[] tokenHash
  ) {

    /** 保存令牌及摘要副本。 */
    public IssuedToken {
      Objects.requireNonNull(rawToken, "rawToken must not be null");
      tokenHash = tokenHash.clone();
    }

    /** 返回摘要副本，避免调用方修改会话标识。 */
    @Override
    public byte[] tokenHash() {
      return tokenHash.clone();
    }

    /** 避免日志输出明文和摘要。 */
    @Override
    public String toString() {
      return "IssuedToken[rawToken=***, tokenHash=***]";
    }
  }
}
