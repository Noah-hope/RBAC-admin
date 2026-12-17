package com.rbac2.unified.service.port.common;

import java.util.Objects;

/** 当前已认证调用方身份，仅包含可信用户标识与登录应用编码。 */
public record CurrentIdentity(
    Long userId,
    String applicationCode
) {

  public CurrentIdentity {
    Objects.requireNonNull(userId, "userId must not be null");
    Objects.requireNonNull(applicationCode, "applicationCode must not be null");
  }
}
