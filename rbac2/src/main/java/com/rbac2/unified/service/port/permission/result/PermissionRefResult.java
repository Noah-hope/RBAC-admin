package com.rbac2.unified.service.port.permission.result;

/**
 * 应用权限树中的按钮权限。
 *
 * @param id 权限 ID
 * @param name 权限名称
 * @param code 权限标识
 */
public record PermissionRefResult(long id, String name, String code, String status, boolean available) {
  public PermissionRefResult(long id, String name, String code) {
    this(id, name, code, "ACTIVE", true);
  }
}
