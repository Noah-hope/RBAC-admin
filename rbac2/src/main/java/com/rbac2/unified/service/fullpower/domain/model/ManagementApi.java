package com.rbac2.unified.service.fullpower.domain.model;

import java.util.Set;

/** 登录后可访问自助接口，其他接口需命中至少一项关联权限。 */
public record ManagementApi(long id, String applicationCode, String operationId, Set<Long> permissionIds) {
  private static final Set<String> SELF_SERVICE = Set.of("getMyPermissions", "getMyApplicationAccess",
      "getRequestablePermissions", "listPermissionRequests", "createPermissionRequest",
      "getPermissionRequest", "withdrawPermissionRequest");

  /** 判断接口是否允许已登录用户自助访问。 */
  public boolean isSelfService() {
    return "permission-center".equals(applicationCode) && SELF_SERVICE.contains(operationId);
  }

  /** 关联权限按任一命中处理。 */
  public boolean allows(Set<Long> granted) {
    return isSelfService() || permissionIds.stream().anyMatch(granted::contains);
  }
}
