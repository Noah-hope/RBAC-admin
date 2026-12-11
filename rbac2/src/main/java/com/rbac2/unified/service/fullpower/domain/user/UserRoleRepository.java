package com.rbac2.unified.service.fullpower.domain.user;

import java.util.List;
import java.util.Set;

/** 存取组织用户的业务角色，保留预置管理角色。 */
public interface UserRoleRepository {
  /** 变更前经完整性校验的最新配置。 */
  record User(long id, String name, Long departmentId, Set<Long> roles) {}

  /** 可选角色及其类型。 */
  record Role(long id, String name, boolean business) {}

  /** 在当前事务锁定目标用户并读取现有业务角色。 */
  List<User> lockUsers(List<Long> ids);

  /** 读取待选角色的名称及类型。 */
  List<Role> findRoles(Set<Long> ids);

  /** 写入差异并为更新后的全部直接角色签名。 */
  void replace(User user, Set<Long> selected);
}
