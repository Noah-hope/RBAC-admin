package com.rbac2.webflux.service.fullpower.domain.model;

import com.rbac2.webflux.service.port.common.ResourceStatus;

/** 会话和权限的应用边界。 */
public record BusinessApplication(Long id, String code, ResourceStatus status) {
  /** 停用应用不再提供授权。 */
  public boolean isActive() {
    return status == ResourceStatus.ACTIVE;
  }
}
