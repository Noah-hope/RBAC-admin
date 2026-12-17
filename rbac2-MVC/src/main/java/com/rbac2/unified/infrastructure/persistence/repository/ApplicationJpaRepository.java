package com.rbac2.unified.infrastructure.persistence.repository;

import com.rbac2.unified.infrastructure.persistence.entity.ApplicationEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** 接入应用的共享 JPA 数据访问接口。 */
public interface ApplicationJpaRepository extends JpaRepository<ApplicationEntity, Long> {

  /** 根据应用编码查询。 */
  Optional<ApplicationEntity> findByCode(String code);
}
