package com.rbac2.webflux.infrastructure.persistence.repository;

import com.rbac2.webflux.infrastructure.persistence.entity.UserEntity;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** 账号与直接角色的只读数据库操作。 */
public interface UserR2dbcRepository extends Repository<UserEntity, Long> {
  /** 查询账号。 */
  Mono<UserEntity> findById(Long id);

  /** 仅投影当前账号的角色标识。 */
  @Query("SELECT role_id FROM sys_user_role WHERE user_id = :userId")
  Flux<Long> findRoleIds(Long userId);
}
