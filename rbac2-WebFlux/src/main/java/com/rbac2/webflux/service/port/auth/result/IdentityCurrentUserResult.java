package com.rbac2.webflux.service.port.auth.result;

import java.util.List;

/** 当前应用内的身份、角色名和权限标识。 */
public record IdentityCurrentUserResult(
    String subject,
    List<String> roles,
    List<String> permissions,
    String no,
    String name) {
  /** 避免日志输出个人信息。 */
  @Override
  public String toString() {
    return "IdentityCurrentUserResult[已隐藏]";
  }
}
