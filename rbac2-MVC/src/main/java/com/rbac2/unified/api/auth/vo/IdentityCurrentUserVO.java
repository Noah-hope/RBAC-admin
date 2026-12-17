package com.rbac2.unified.api.auth.vo;

import java.util.List;

/** 当前应用内的身份、角色名和权限标识。 */
public record IdentityCurrentUserVO(
    String subject,
    List<String> roles,
    List<String> permissions,
    String no,
    String name) {
  /** 避免输出凭据和个人信息。 */
  @Override
  public String toString() {
    return "IdentityCurrentUserVO[已隐藏]";
  }
}
