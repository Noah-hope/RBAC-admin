package com.rbac2.unified.service.port.auth.result;

/** 指定部门直属用户及部门信息。 */
public record IdentityDepartmentUserResult(
    String userId,
    String no,
    String name,
    Long departmentId,
    String departmentName) {
  /** 避免日志输出个人信息。 */
  @Override
  public String toString() {
    return "IdentityDepartmentUserResult[已隐藏]";
  }
}
