package com.rbac2.unified.infrastructure.persistence.repository;

import com.rbac2.unified.infrastructure.persistence.entity.ConstraintRuleEntity;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.TargetType;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** 授权约束的共享 JPA 数据访问接口。 */
public interface ConstraintRuleJpaRepository extends JpaRepository<ConstraintRuleEntity, Long>,
    JpaSpecificationExecutor<ConstraintRuleEntity> {

  /** 读取指定关系下的约束规则。 */
  List<ConstraintRuleEntity> findByTargetTypeAndStatus(TargetType targetType, ResourceStatus status);
}
