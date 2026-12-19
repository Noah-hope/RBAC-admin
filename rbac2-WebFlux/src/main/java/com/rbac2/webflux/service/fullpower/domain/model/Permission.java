package com.rbac2.webflux.service.fullpower.domain.model;

import com.rbac2.webflux.service.port.common.ResourceStatus;

/** 菜单或按钮，独立按钮没有所属菜单。 */
public record Permission(Long id, Long applicationId, Long parentId, String code, ResourceStatus status) {
  /** 只承认会话所属应用的启用项。 */
  public boolean activeIn(BusinessApplication application) {
    return applicationId.equals(application.id()) && application.isActive() && status == ResourceStatus.ACTIVE;
  }
}
