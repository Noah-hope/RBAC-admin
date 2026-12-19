package com.rbac2.webflux.service.port.auth;

/** 校验权限管理工程签发的单应用令牌。 */
public interface TokenService {
  /** 验签后返回会话检索摘要和待核对的声明。 */
  VerifiedToken verify(String token);

  /** 原始令牌不离开验签边界。 */
  record VerifiedToken(byte[] hash, String subject, String audience) {
    /** 避免输出摘要和身份声明。 */
    @Override
    public String toString() {
      return "VerifiedToken[已隐藏]";
    }
  }
}
