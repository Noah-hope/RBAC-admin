package com.rbac2.unified.service.port.auth.gateway;

/** 维护角色直接权限集合的完整性。 */
public interface RolePermissionIntegrity<T> {
  /** 权限关联更新后，按最新配置签名。 */
  void signRole(T role);
}
