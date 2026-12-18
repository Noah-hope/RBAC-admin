package com.rbac2.unified.service.port.common;

/** 当前调用人在会话所属应用内的授权判断。 */
public interface Authorization {

  /** 判断是否持有指定的有效菜单或按钮权限。 */
  boolean hasPermission(String permissionCode);

  /** 判断是否可以访问指定接口。 */
  boolean canAccessApi(String operationId);
}
