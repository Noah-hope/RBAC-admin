package com.rbac2.unified.api.auth.vo;

/** 仅返回本次签发的令牌，expiresIn 单位为秒。 */
public record LoginVO(
    String accessToken,
    String tokenType,
    long expiresIn) {
  /** 避免输出凭据和个人信息。 */
  @Override
  public String toString() {
    return "LoginVO[已隐藏]";
  }
}
