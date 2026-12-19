package com.rbac2.webflux.service.fullpower.domain.model;

import java.util.Collections;
import java.util.Set;

/** 一个接入应用中登记的接口及其权限关联。 */
public record Api(Long applicationId, String operationId, Set<Long> permissionIds) {
  /** 同应用的任一关联权限生效即可访问。 */
  public boolean allows(Long appId, Set<Long> effectivePermissions) {
    return applicationId.equals(appId) && !Collections.disjoint(permissionIds, effectivePermissions);
  }
}
