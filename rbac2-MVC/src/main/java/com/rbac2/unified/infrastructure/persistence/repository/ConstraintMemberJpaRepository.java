package com.rbac2.unified.infrastructure.persistence.repository;

import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMemberEntity;
import com.rbac2.unified.service.port.constraint.TargetType;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 约束成员的共享 JPA 数据访问接口。 */
public interface ConstraintMemberJpaRepository extends JpaRepository<ConstraintMemberEntity, ConstraintMemberEntity.Key> {

  /** 批量读取约束成员。 */
  List<ConstraintMemberEntity> findByRuleIdIn(Collection<Long> ruleIds);

  /** 按规则对象类型检查角色或权限引用，包含停用规则。 */
  @Query("""
      select count(m) > 0 from ConstraintMemberEntity m, ConstraintRuleEntity r
      where m.ruleId = r.id and r.targetType = :targetType and m.memberId = :memberId
      """)
  boolean existsReference(@Param("targetType") TargetType targetType, @Param("memberId") Long memberId);
}
