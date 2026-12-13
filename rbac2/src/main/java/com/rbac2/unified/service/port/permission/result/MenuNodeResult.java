package com.rbac2.unified.service.port.permission.result;

import java.util.List;

/**
 * 应用权限树中的菜单及其按钮。
 *
 * @param id 菜单权限 ID
 * @param name 菜单名称
 * @param code 菜单权限标识
 * @param buttons 菜单下的按钮权限
 */
public record MenuNodeResult(long id, String name, String code, List<PermissionRefResult> buttons,
                         String status, boolean available) {
  public MenuNodeResult(long id, String name, String code, List<PermissionRefResult> buttons) {
    this(id, name, code, buttons, "ACTIVE", true);
  }
}
