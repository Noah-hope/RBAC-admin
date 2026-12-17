package com.rbac2.unified.infrastructure.persistence.repository;

import com.rbac2.unified.infrastructure.persistence.entity.RoleInheritanceEntity;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** 角色直接继承关系的共享 JPA 数据访问接口。 */
public interface RoleInheritanceJpaRepository extends JpaRepository<RoleInheritanceEntity, RoleInheritanceEntity.Key> {

  /** 批量读取角色直接继承关系。 */
  List<RoleInheritanceEntity> findByRoleIdIn(Collection<Long> roleIds);

  /** 按关联目标反查角色直接继承关系。 */
  List<RoleInheritanceEntity> findByParentRoleIdIn(Collection<Long> parentRoleIds);

  /** 检查关联目标是否仍被引用。 */
  boolean existsByParentRoleId(Long parentRoleId);
}
