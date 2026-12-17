package com.rbac2.unified.api.auth.vo;

/** 指定部门直属用户及部门信息。 */
public record IdentityDepartmentUserVO(
    String userId,
    String no,
    String name,
    Long departmentId,
    String departmentName) {
  /** 避免输出凭据和个人信息。 */
  @Override
  public String toString() {
    return "IdentityDepartmentUserVO[已隐藏]";
  }
}
