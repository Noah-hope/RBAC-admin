package com.rbac2.unified.service.fullpower.domain.repository;

import com.rbac2.unified.service.fullpower.domain.model.RoleAssignmentChange;
import com.rbac2.unified.service.fullpower.domain.model.User;
import com.rbac2.unified.service.fullpower.domain.model.User.AssignedRole;
import java.util.List;
import java.util.Set;

/** 存取组织用户的业务角色，保留预置管理角色。 */
public interface UserRoleRepository {

  /** 在当前事务锁定目标用户并恢复为 {@link User} 领域对象列表。 */
  List<User> lockUsers(List<Long> ids);

  /** 读取待选角色的名称及类型。 */
  List<AssignedRole> findRoles(Set<Long> ids);

  /** 写入差异并为更新后的全部直接角色签名。 */
  void replace(long userId, RoleAssignmentChange change);
}
