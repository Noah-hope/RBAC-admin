package com.rbac2.unified.service.port.permission.command;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 修改权限的业务命令，只修改出现的字段，显式传 null 视为请求不合法。
 *
 * <p>全部不填时由 Service 按业务规则拒绝。
 */
@Getter
@AllArgsConstructor
public final class UpdatePermissionCommand {
  private final String status;
  private final List<  Long> apiIds;
  private final String name;
  private final String code;
}
