package com.rbac2.webflux.service.fullpower.domain.repository;

import com.rbac2.webflux.service.fullpower.domain.model.LoginSession;
import reactor.core.publisher.Mono;

/** 令牌摘要对应的会话的只读仓储。 */
public interface LoginSessionRepository {
  /** 查找令牌摘要对应的会话。 */
  Mono<LoginSession> findByTokenHash(byte[] hash);
}
