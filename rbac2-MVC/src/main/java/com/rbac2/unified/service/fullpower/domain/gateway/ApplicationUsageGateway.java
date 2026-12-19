package com.rbac2.unified.service.fullpower.domain.gateway;

/** 供应用删除前查询其他聚合对它的引用。 */
public interface ApplicationUsageGateway {

  /** 检查应用下是否还有权限。 */
  boolean hasPermissions(Long applicationId);

  /** 检查应用下是否还有接口。 */
  boolean hasApis(Long applicationId);
}
