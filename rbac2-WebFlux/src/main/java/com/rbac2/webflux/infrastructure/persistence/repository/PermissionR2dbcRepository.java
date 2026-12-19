package com.rbac2.webflux.infrastructure.persistence.repository;

import com.rbac2.webflux.infrastructure.persistence.entity.PermissionEntity;
import org.springframework.data.repository.Repository;
import reactor.core.publisher.Flux;

/** 权限的只读数据库操作。 */
public interface PermissionR2dbcRepository extends Repository<PermissionEntity, Long> {
  /** 按应用读取菜单和按钮。 */
  Flux<PermissionEntity> findByApplicationId(Long applicationId);
}
