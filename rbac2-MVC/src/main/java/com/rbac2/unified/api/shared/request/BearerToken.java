package com.rbac2.unified.api.shared.request;

import com.rbac2.unified.service.port.error.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 当前请求只解析一次令牌。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BearerToken {
  private static final String ATTRIBUTE = BearerToken.class.getName();

  /** 认证和注销共享同一令牌。 */
  public static String require(HttpServletRequest request) {
    if (request.getAttribute(ATTRIBUTE) instanceof String token) {
      return token;
    }
    String header = request.getHeader("Authorization");
    String token = header != null && header.regionMatches(true, 0, "Bearer ", 0, 7)
        ? header.substring(7).strip() : "";
    if (token.isEmpty()) {
      throw BusinessException.unauthenticated("缺少有效的 Bearer 令牌");
    }
    request.setAttribute(ATTRIBUTE, token);
    return token;
  }
}
