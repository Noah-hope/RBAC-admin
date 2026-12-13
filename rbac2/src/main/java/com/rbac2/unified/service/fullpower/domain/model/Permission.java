package com.rbac2.unified.service.fullpower.domain.model;

/** 授权图中的有效权限及其所属应用。 */
public record Permission(long id, String name, String code, String type, Long parentId, long applicationId,
                         String applicationCode, String applicationName, boolean available) {

  /** 按钮必须与所属菜单一起授权。 */
  public boolean isButton() {
    return parentId != null;
  }

  /** 登录权限使用独立的固定入口。 */
  public boolean login() {
    return PermissionType.LOGIN.name().equals(type);
  }
}
