package com.rbac2.unified.infrastructure.persistence.repository;

import com.rbac2.unified.infrastructure.persistence.entity.UserEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** 用户的共享 JPA 数据访问接口。 */
public interface UserJpaRepository extends JpaRepository<UserEntity, Long>,
    JpaSpecificationExecutor<UserEntity> {

  /** 根据登录账号查询用户。 */
  Optional<UserEntity> findByUsername(String username);

  /** 检查部门是否仍有用户。 */
  boolean existsByDepartmentId(Long departmentId);
}
