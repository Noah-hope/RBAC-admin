package com.rbac2.unified.service.fullpower.domain.gateway;

/** 供部门删除前查询其他聚合对它的引用。 */
public interface DepartmentUsageGateway {

  /** 检查是否有直接归属该部门的用户，包括停用账号。 */
  boolean hasUsers(Long departmentId);
}
