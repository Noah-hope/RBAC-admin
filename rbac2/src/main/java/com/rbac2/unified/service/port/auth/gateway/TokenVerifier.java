package com.rbac2.unified.service.port.auth.gateway;

import com.rbac2.unified.service.shared.AuthenticationFailure;

/** 校验访问令牌并返回会话认证所需声明。 */
public interface TokenVerifier {
  /**
   * 校验令牌签名、签发者和有效期。
   *
   * @param token 原始 JWT 字符串
   * @return 校验通过的令牌主体及受众
   * @throws AuthenticationFailure 令牌无效或已过期
   */
  VerifiedToken verify(String token);
}
