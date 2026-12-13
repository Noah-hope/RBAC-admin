package com.rbac2.unified.infrastructure.persistence.mapper;

import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMember;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** 管理规则成员以及删除资源前的引用检查。 */
public interface ConstraintMemberMapper extends JpaRepository<ConstraintMember, Long> {
  /** 读取一条规则的成员。 */
  List<ConstraintMember> findByConstraintIdOrderByIdAsc(long constraintId);

  /** 批量加载启用规则的成员。 */
  List<ConstraintMember> findByConstraintIdInOrderByIdAsc(Collection<Long> ids);

  /** 角色是否仍为任意规则的成员。 */
  boolean existsByRoleId(long id);

  /** 权限是否仍为任意规则的成员。 */
  boolean existsByPermissionIdIn(Collection<Long> ids);
}
