package com.rbac2.unified.infrastructure.persistence.repository;

import com.rbac2.unified.infrastructure.persistence.entity.UserRoleEntity;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** 用户直接分配的角色的共享 JPA 数据访问接口。 */
public interface UserRoleJpaRepository extends JpaRepository<UserRoleEntity, UserRoleEntity.Key> {

  /** 批量读取用户直接分配的角色。 */
  List<UserRoleEntity> findByUserIdIn(Collection<Long> userIds);

  /** 按关联目标反查用户直接分配的角色。 */
  List<UserRoleEntity> findByRoleIdIn(Collection<Long> roleIds);

  /** 检查关联目标是否仍被引用。 */
  boolean existsByRoleId(Long roleId);

  /** 检查是否仍有关联。 */
  boolean existsByUserId(Long userId);
}
