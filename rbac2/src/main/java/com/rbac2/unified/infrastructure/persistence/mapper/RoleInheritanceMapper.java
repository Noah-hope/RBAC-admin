package com.rbac2.unified.infrastructure.persistence.mapper;

import com.rbac2.unified.infrastructure.persistence.entity.RoleInheritance;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** sys_role_inheritance 表的数据访问接口；继承图由 Service 整体读取后在内存中计算。 */
public interface RoleInheritanceMapper extends JpaRepository<RoleInheritance, RoleInheritance.Key> {

  /**
   * 判断角色是否作为子角色或父角色出现在继承关系中；两个参数传同一个角色 ID，用于删除前检查。
   *
   * @param roleId 作为子角色匹配的角色 ID
   * @param inheritedRoleId 作为父角色匹配的角色 ID
   * @return 存在任一继承关系时为 true
   */
  boolean existsByRoleIdOrInheritedRoleId(long roleId, long inheritedRoleId);

  /** 查询指定角色直接继承的全部父角色关联。 */
  List<RoleInheritance> findByRoleId(long roleId);

  /** 批量查询多个角色直接继承的父角色关联。 */
  List<RoleInheritance> findByRoleIdIn(Collection<Long> roleIds);
}
