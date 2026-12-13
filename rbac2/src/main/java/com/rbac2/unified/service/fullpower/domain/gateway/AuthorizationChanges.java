package com.rbac2.unified.service.fullpower.domain.gateway;

import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule;
import java.util.List;
import java.util.Set;

/** 授权相关资源写入时使用的变更锁与约束校验。 */
public interface AuthorizationChanges {
  /** 在写入前锁定授权变更。 */
  void lockChanges();

  /** 检查角色配置对现有授权的影响。 */
  void validateRoleConfiguration();

  /** 检查用户角色变更并限定可见的冲突主体。 */
  void validateAssignments(Set<Long> visibleDepartments);

  /** 将存量授权冲突转换为统一业务失败。 */
  void reject(AuthorizationRule rule, List<AuthorizationRule.Violation> violations);
}
