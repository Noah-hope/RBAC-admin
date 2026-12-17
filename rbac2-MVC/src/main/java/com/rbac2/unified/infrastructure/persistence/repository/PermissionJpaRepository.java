package com.rbac2.unified.infrastructure.persistence.repository;

import com.rbac2.unified.infrastructure.persistence.entity.PermissionEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** 权限的共享 JPA 数据访问接口。 */
public interface PermissionJpaRepository extends JpaRepository<PermissionEntity, Long> {

  /** 检查菜单是否仍有关联按钮。 */
  boolean existsByParentId(Long parentId);

  /** 检查应用下是否仍有权限。 */
  boolean existsByApplicationId(Long applicationId);

  /** 读取应用下的全部权限。 */
  List<PermissionEntity> findByApplicationId(Long applicationId);

  /** 按应用和标识查询权限。 */
  Optional<PermissionEntity> findByApplicationIdAndCode(Long applicationId, String code);
}
