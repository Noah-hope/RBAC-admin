package com.rbac2.unified.service.fullpower.domain.gateway;

/** 供权限删除前查询其他聚合对它的引用。 */
public interface PermissionUsageGateway {

  /** 检查是否有角色直接获授该权限。 */
  boolean hasRoles(Long permissionId);

  /** 检查是否有关联该权限的接口。 */
  boolean hasApis(Long permissionId);

  /** 检查角色与权限规则的引用，包括停用规则。 */
  boolean isReferencedByRule(Long permissionId);
}
