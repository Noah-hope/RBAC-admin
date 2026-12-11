package com.rbac2.unified.service.fullpower.domain.user;

import java.util.Optional;
import java.util.Set;

/** 授权详情需要的组织用户资料和直接角色。 */
public interface AuthorizationAccountRepository {
  /** 用户的公开资料、组织位置和即时状态。 */
  record Account(long id, String username, String name, long departmentId, String department, String status) {}

  /** 查询组织归属，用于保护详情读取。 */
  Optional<Long> department(long id);

  /** 在完成范围校验后读取已校验的用户资料。 */
  Account account(long id);

  /** 校验并返回包括管理角色在内的直接分配。 */
  Set<Long> directRoles(long id);
}
