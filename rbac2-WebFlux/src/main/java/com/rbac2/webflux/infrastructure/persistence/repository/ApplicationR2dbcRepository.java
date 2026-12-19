package com.rbac2.webflux.infrastructure.persistence.repository;

import com.rbac2.webflux.infrastructure.persistence.entity.ApplicationEntity;
import org.springframework.data.repository.Repository;
import reactor.core.publisher.Mono;

/** 应用的只读数据库操作。 */
public interface ApplicationR2dbcRepository extends Repository<ApplicationEntity, Long> {
  /** 按会话所属应用标识查询。 */
  Mono<ApplicationEntity> findById(Long id);

  /** 按编码定位应用。 */
  Mono<ApplicationEntity> findByCode(String code);
}
