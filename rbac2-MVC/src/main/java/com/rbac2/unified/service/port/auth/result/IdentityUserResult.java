package com.rbac2.unified.service.port.auth.result;

/** 接入方查询的统一身份。 */
public record IdentityUserResult(String userId, String no, String name) {
  /** 避免日志输出个人信息。 */
  @Override
  public String toString() {
    return "IdentityUserResult[已隐藏]";
  }
}
