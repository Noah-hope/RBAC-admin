package com.rbac2.unified.service.port.user.command;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 修改用户的业务命令，只修改出现的字段，显式传 null 视为请求不合法。
 *
 * <p>全部不填时由 Service 按业务规则拒绝。
 */
@Getter
@AllArgsConstructor
public final class UpdateUserCommand {
  private final String username;
  private final String name;
  private final String phone;
  private final boolean phoneProvided;
  private final Long departmentId;
  private final String status;
  private final Boolean departmentAdministrator;
}
