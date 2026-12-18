package com.rbac2.unified.infrastructure.persistence.repository;

import com.rbac2.unified.infrastructure.persistence.entity.RoleEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** 角色的共享 JPA 数据访问接口。 */
public interface RoleJpaRepository extends JpaRepository<RoleEntity, Long>,
    JpaSpecificationExecutor<RoleEntity> {

  /** 按全局唯一名称查找角色，包含停用角色。 */
  Optional<RoleEntity> findByName(String name);
}
