package com.rbac2.unified.service.port.role.command;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 角色配置业务命令，用于新增、修改角色和角色创建申请。
 *
 * <p>名称和说明与 {@link Role} 同名。
 */
@Getter
@AllArgsConstructor
public final class ConfigureRoleCommand {
  private String name;
  private String description;
  private List<   Long> permissionIds;
  private List<   Long> inheritedRoleIds;
}
