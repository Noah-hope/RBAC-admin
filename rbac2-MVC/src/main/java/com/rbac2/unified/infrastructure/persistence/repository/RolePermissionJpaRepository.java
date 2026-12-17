package com.rbac2.unified.infrastructure.persistence.repository;

import com.rbac2.unified.infrastructure.persistence.entity.RolePermissionEntity;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** 角色直接获得的权限的共享 JPA 数据访问接口。 */
public interface RolePermissionJpaRepository extends JpaRepository<RolePermissionEntity, RolePermissionEntity.Key> {

  /** 批量读取角色直接获得的权限。 */
  List<RolePermissionEntity> findByRoleIdIn(Collection<Long> roleIds);

  /** 按关联目标反查角色直接获得的权限。 */
  List<RolePermissionEntity> findByPermissionIdIn(Collection<Long> permissionIds);

  /** 检查关联目标是否仍被引用。 */
  boolean existsByPermissionId(Long permissionId);
}
