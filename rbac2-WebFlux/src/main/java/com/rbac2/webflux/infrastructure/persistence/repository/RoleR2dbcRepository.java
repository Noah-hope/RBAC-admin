package com.rbac2.webflux.infrastructure.persistence.repository;

import com.rbac2.webflux.infrastructure.persistence.entity.RoleEntity;
import com.rbac2.webflux.infrastructure.persistence.entity.RoleInheritanceEntity;
import com.rbac2.webflux.infrastructure.persistence.entity.RolePermissionEntity;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.Repository;
import reactor.core.publisher.Flux;

/** 角色及关联的只读数据库操作。 */
public interface RoleR2dbcRepository extends Repository<RoleEntity, Long> {
  /** 查询全部角色。 */
  Flux<RoleEntity> findAll();

  /** 读取直接继承边。 */
  @Query("SELECT role_id, parent_role_id FROM sys_role_inheritance")
  Flux<RoleInheritanceEntity> findInheritance();

  /** 读取所有应用的直接权限用于验签。 */
  @Query("SELECT role_id, permission_id FROM sys_role_permission")
  Flux<RolePermissionEntity> findGrants();
}
