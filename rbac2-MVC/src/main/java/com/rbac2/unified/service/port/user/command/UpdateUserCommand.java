package com.rbac2.unified.service.port.user.command;

/** 调动后保留角色，phoneSpecified 为假时保留原电话，为真且 phone 为空时清除。 */
public record UpdateUserCommand(
    String username,
    String name,
    String phone,
    Long departmentId,
    boolean phoneSpecified) {
  /** 避免日志输出个人信息。 */
  @Override
  public String toString() {
    return "UpdateUserCommand[已隐藏]";
  }
}
