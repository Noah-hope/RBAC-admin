package com.rbac2.webflux.service.fullpower.domain.model;

import java.util.Collections;
import java.util.Set;

/** 【GRASP 13.1 信息专家】接口持有所属应用编号和关联权限，可以直接判断调用方的有效权限是否满足访问条件。 */
public record Api(Long applicationId, String operationId, Set<Long> permissionIds) {
  /** 同应用的任一关联权限生效即可访问。 */
  public boolean allows(Long appId, Set<Long> effectivePermissions) {
    return applicationId.equals(appId) && !Collections.disjoint(permissionIds, effectivePermissions);
  }
}
