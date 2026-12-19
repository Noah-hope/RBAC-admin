package com.rbac2.webflux.service.fullpower.domain.model;

import com.rbac2.webflux.service.port.common.ResourceStatus;
import java.util.Set;

/** 角色只保存直接父角色和直接权限。 */
public record Role(Long id, String name, ResourceStatus status, Set<Long> parentIds, Set<Long> permissionIds) {
  /** 停用角色阻断当前继承路径。 */
  public boolean isActive() {
    return status == ResourceStatus.ACTIVE;
  }
}
