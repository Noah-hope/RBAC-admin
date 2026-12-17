package com.rbac2.unified.infrastructure.persistence.repository;

import com.rbac2.unified.infrastructure.persistence.entity.ApiPermissionEntity;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** 接口关联权限的共享 JPA 数据访问接口。 */
public interface ApiPermissionJpaRepository extends JpaRepository<ApiPermissionEntity, ApiPermissionEntity.Key> {

  /** 批量读取接口关联权限。 */
  List<ApiPermissionEntity> findByApiIdIn(Collection<Long> apiIds);

  /** 按关联目标反查接口关联权限。 */
  List<ApiPermissionEntity> findByPermissionIdIn(Collection<Long> permissionIds);

  /** 检查关联目标是否仍被引用。 */
  boolean existsByPermissionId(Long permissionId);

  /** 检查是否仍有关联。 */
  boolean existsByApiId(Long apiId);
}
