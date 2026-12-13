package com.rbac2.unified.service.port.department.command;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 修改部门的业务命令，只修改出现的字段。
 *
 * <p>名称显式传 null 视为请求不合法；上级部门显式传 null 表示改为顶级部门，因此记录 parentId 是否出现。
 * 两项都不填时由 Service 按业务规则拒绝。
 */
@Getter
@AllArgsConstructor
public final class UpdateDepartmentCommand {
  private final String name;
  private final Long parentId;
  private final boolean parentProvided;
}
