package com.rbac2.webflux.service.fullpower.domain.repository;

import com.rbac2.webflux.service.fullpower.domain.model.Role;
import reactor.core.publisher.Flux;

/** 完整角色继承关系与直接授权的只读仓储。 */
public interface RoleRepository {
  /** 查找完整角色继承关系与直接授权。 */
  Flux<Role> findAll();
}
