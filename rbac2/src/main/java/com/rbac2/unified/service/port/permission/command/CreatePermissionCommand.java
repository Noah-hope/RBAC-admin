package com.rbac2.unified.service.port.permission.command;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** 登记权限的业务命令；名称、标识、类型和上级与 {@link Permission} 同名。 */
@Getter
@AllArgsConstructor
public final class CreatePermissionCommand {
  private String name;
  private String code;
  private String type;
  private Long parentId;
  private List<  Long> apiIds;
}
