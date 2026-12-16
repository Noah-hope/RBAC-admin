package com.rbac2.unified.service.port.user.command;

/** 创建用户，初始密码仅用于生成摘要。 */
public record CreateUserCommand(
    String username,
    String name,
    String phone,
    Long departmentId,
    String initialPassword) {
  /** 避免输出凭据。 */
  @Override
  public String toString() {
    return "CreateUserCommand[已隐藏]";
  }
}
