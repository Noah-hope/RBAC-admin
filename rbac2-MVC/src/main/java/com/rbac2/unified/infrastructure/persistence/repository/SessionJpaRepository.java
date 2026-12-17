package com.rbac2.unified.infrastructure.persistence.repository;

import com.rbac2.unified.infrastructure.persistence.entity.SessionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

/** 登录会话的共享 JPA 数据访问接口。 */
public interface SessionJpaRepository extends JpaRepository<SessionEntity, byte[]> {

  /** 清除用户的全部会话。 */
  void deleteByUserId(Long userId);

  /** 清除应用的全部会话。 */
  void deleteByApplicationId(Long applicationId);
}
