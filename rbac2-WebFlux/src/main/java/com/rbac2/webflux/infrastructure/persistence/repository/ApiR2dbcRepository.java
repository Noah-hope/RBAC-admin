package com.rbac2.webflux.infrastructure.persistence.repository;

import com.rbac2.webflux.infrastructure.persistence.entity.ApiEntity;
import com.rbac2.webflux.infrastructure.persistence.entity.ApiPermissionEntity;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.Repository;
import reactor.core.publisher.Flux;

/** 接口及关联的只读数据库操作。 */
public interface ApiR2dbcRepository extends Repository<ApiEntity, Long> {
  /** 只读取当前应用的接口。 */
  Flux<ApiEntity> findByApplicationId(Long applicationId);

  /** 仅查询当前应用的接口绑定。 */
  @Query("""
      SELECT p.api_id, p.permission_id FROM sys_api_permission p
      JOIN sys_api a ON a.id = p.api_id WHERE a.application_id = :applicationId
      """)
  Flux<ApiPermissionEntity> findPermissions(Long applicationId);
}
