package com.rbac.rbac1unified.service.ddd.application.lifecycle;

import java.util.Collection;

/** 查询跨聚合引用，删除前由应用编排作出决策。 */
public interface ResourceReferences {
  /** 判断用户是否有角色或待审核申请。 */
  boolean userReferenced(long id);

  /** 判断权限是否仍被授权、规则或申请引用。 */
  boolean permissionsReferenced(Collection<Long> ids);
}
