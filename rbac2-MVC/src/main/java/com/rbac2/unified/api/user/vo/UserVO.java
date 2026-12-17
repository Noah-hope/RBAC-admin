package com.rbac2.unified.api.user.vo;

import com.rbac2.unified.service.port.common.ResourceStatus;
import java.util.List;

/** 用户资料及直接角色，不包含密码。 */
public record UserVO(
    Long id,
    ResourceStatus status,
    String username,
    String name,
    String phone,
    Long departmentId,
    List<Long> roleIds) {
  /** 避免输出凭据和个人信息。 */
  @Override
  public String toString() {
    return "UserVO[已隐藏]";
  }
}
