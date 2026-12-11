package com.rbac2.unified.service.port.user.command;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 新增用户的业务命令。
 *
 * <p>用户名、姓名、部门和状态与 {@link UserAccount} 同名，由 CloneFactory 拷贝；初始密码只用于计算摘要，
 * 是否任命部门管理员另行处理。
 */
@Getter
@AllArgsConstructor
public final class CreateUserCommand {
  private String username;
  private String initialPassword;
  private String name;
  private String phone;
  private Long departmentId;
  private String status;
  private Boolean departmentAdministrator;
}
