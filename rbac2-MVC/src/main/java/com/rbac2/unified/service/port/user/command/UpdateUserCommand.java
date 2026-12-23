package com.rbac2.unified.service.port.user.command;

/** 更新用户资料，密码为 null 时保留原摘要，调动后保留角色。 */
public record UpdateUserCommand(
    String username,
    String name,
    String phone,
    Long departmentId,
    String password) {
  /** 避免日志输出凭据和个人信息。 */
  @Override
  public String toString() {
    return "UpdateUserCommand[已隐藏]";
  }
}
