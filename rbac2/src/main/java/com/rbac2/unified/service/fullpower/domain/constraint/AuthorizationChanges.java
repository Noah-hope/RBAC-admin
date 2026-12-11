package com.rbac2.unified.service.fullpower.domain.constraint;

import java.util.Set;

/** 授权相关资源写入时使用的变更锁与约束校验。 */
public interface AuthorizationChanges {
  void lockChanges();

  void validateRoleConfiguration();

  void validateAssignments(Set<Long> visibleDepartments);
}
