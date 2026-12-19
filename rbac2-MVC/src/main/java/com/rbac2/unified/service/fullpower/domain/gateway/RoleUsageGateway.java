package com.rbac2.unified.service.fullpower.domain.gateway;

/** 供角色删除前查询其他聚合对它的引用。 */
public interface RoleUsageGateway {

  /** 检查是否有用户直接持有该角色。 */
  boolean hasUsers(Long roleId);

  /** 检查用户与角色规则的引用，包括停用规则。 */
  boolean isReferencedByRule(Long roleId);
}
