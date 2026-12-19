package com.rbac2.webflux.service.port.auth;

import com.rbac2.webflux.service.port.auth.result.AuthenticatedSessionResult;
import reactor.core.publisher.Mono;

/** 高频工程仅校验已有会话。 */
public interface SessionUseCase {
  /** 校验令牌并加载仍然有效的会话。 */
  Mono<AuthenticatedSessionResult> authenticate(String token);
}
