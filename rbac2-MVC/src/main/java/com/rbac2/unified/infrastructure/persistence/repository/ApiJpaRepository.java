package com.rbac2.unified.infrastructure.persistence.repository;

import com.rbac2.unified.infrastructure.persistence.entity.ApiEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** 接口的共享 JPA 数据访问接口。 */
public interface ApiJpaRepository extends JpaRepository<ApiEntity, Long>,
    JpaSpecificationExecutor<ApiEntity> {

  /** 检查应用下是否仍有接口。 */
  boolean existsByApplicationId(Long applicationId);

  /** 读取应用下的全部接口。 */
  List<ApiEntity> findByApplicationId(Long applicationId);

  /** 按应用和标识查询接口。 */
  Optional<ApiEntity> findByApplicationIdAndOperationId(Long applicationId, String operationId);
}
