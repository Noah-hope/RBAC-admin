package com.rbac2.unified.service.port.user.command;

/** 更新用户资料，手机号必填，调动后保留角色。 */
public record UpdateUserCommand(
    String username,
    String name,
    String phone,
    Long departmentId) {
  /** 避免日志输出个人信息。 */
  @Override
  public String toString() {
    return "UpdateUserCommand[已隐藏]";
  }
}
