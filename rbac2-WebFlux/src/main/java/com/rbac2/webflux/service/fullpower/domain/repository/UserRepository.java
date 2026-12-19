package com.rbac2.webflux.service.fullpower.domain.repository;

import com.rbac2.webflux.service.fullpower.domain.model.User;
import reactor.core.publisher.Mono;

/** 用户及直接角色的只读仓储。 */
public interface UserRepository {
  /** 查找用户及直接角色。 */
  Mono<User> findById(Long id);
}
