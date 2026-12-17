package com.rbac2.unified.api.shared.request;

/** 权限和接口标识均须能作为单个 URL 路径段使用。 */
public final class IdentifierPatterns {
  public static final String PATH_IDENTIFIER = "^(?![.]{1,2}$)[A-Za-z0-9._:-]+$";

  private IdentifierPatterns() {
  }
}
