package com.rbac2.unified.service.port.auth.result;

/** 仅返回本次签发的令牌，expiresIn 单位为秒。 */
public record LoginResult(
        String accessToken,
        String tokenType,
        long expiresIn)
{
  /** 避免输出凭据。 */
  @Override
  public String toString() {
    return "LoginResult[已隐藏]";
  }
}
