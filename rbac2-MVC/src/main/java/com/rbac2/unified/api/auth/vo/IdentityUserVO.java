package com.rbac2.unified.api.auth.vo;

/** 接入方查询的统一身份。 */
public record IdentityUserVO(
    String userId,
    String no,
    String name) {
  /** 避免输出凭据和个人信息。 */
  @Override
  public String toString() {
    return "IdentityUserVO[已隐藏]";
  }
}
