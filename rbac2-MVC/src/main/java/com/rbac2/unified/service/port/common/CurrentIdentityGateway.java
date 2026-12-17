package com.rbac2.unified.service.port.common;

/** 读取当前请求的已认证身份；无有效身份时抛出 UNAUTHENTICATED 业务异常。 */
public interface CurrentIdentityGateway {

  CurrentIdentity currentIdentity();
}
