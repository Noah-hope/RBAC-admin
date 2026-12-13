package com.rbac2.unified.infrastructure.persistence.mapper;

import com.rbac2.unified.infrastructure.persistence.entity.ConstraintRule;
import com.rbac2.unified.service.port.constraint.type.ConstraintType.Relation;
import com.rbac2.unified.service.port.constraint.type.ConstraintType.Type;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** 按状态加载规则及分页查询规则摘要。 */
public interface ConstraintRuleMapper extends JpaRepository<ConstraintRule, Long> {
  /** 按确定顺序返回所有已启用规则。 */
  List<ConstraintRule> findByStatusOrderByIdAsc(String status);

  /** 同一关系下的全部规则，包括尚未启用的配置。 */
  List<ConstraintRule> findByTypeAndRelationOrderByIdAsc(Type type, Relation relation);

  /** 组合筛选规则。 */
  @Query("""
      select r from ConstraintRule r
      where (:type is null or r.type = :type)
        and (:relation is null or r.relation = :relation)
        and (:status is null or r.status = :status)
      order by r.id
      """)
  Page<ConstraintRule> search(Type type, Relation relation, String status, Pageable pageable);
}
