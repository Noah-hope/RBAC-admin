package com.rbac2.unified.infrastructure.persistence.repository;

import com.rbac2.unified.infrastructure.persistence.entity.DepartmentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** 部门的共享 JPA 数据访问接口。 */
public interface DepartmentJpaRepository extends JpaRepository<DepartmentEntity, Long>,
    JpaSpecificationExecutor<DepartmentEntity> {

  /** 检查是否仍有下级部门。 */
  boolean existsByParentId(Long parentId);
}
