package com.rbac2.unified.infrastructure.persistence.repository;

import com.rbac2.unified.infrastructure.persistence.entity.UserEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 用户的共享 JPA 数据访问接口。 */
public interface UserJpaRepository extends JpaRepository<UserEntity, Long>,
    JpaSpecificationExecutor<UserEntity> {

  /** 根据登录账号查询用户。 */
  Optional<UserEntity> findByUsername(String username);

  /** 仅查询仍存在的用户 ID，无需加载用户资料和角色。 */
  @Query("select u.id from UserEntity u where u.id in :userIds")
  Set<Long> findExistingIds(@Param("userIds") Collection<Long> userIds);

  /** 限定可见部门，按稳定顺序返回加密资料供关键字筛选。 */
  List<UserEntity> findByDepartmentIdInOrderByIdAsc(Collection<Long> departmentIds);

  /** 检查部门是否仍有用户。 */
  boolean existsByDepartmentId(Long departmentId);
}
