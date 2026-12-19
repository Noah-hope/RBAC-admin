package com.rbac2.webflux.service.port.common;

import reactor.core.publisher.Mono;

/** 读取当前订阅绑定的身份。 */
public interface CurrentIdentityGateway {
  /** 缺少可信上下文时拒绝访问。 */
  Mono<CurrentIdentity> currentIdentity();
}
