package com.rbac2.unified.infrastructure.persistence.repository;

import com.rbac2.unified.infrastructure.persistence.entity.RoleEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** 角色的共享 JPA 数据访问接口。 */
public interface RoleJpaRepository extends JpaRepository<RoleEntity, Long>,
    JpaSpecificationExecutor<RoleEntity> {
}
