package com.rbac2.unified.service.port.user.result;

import com.rbac2.unified.service.port.common.ResourceStatus;
import java.util.List;

/** 用户资料及直接角色，不包含密码。 */
public record UserResult(
    Long id,
    ResourceStatus status,
    String username,
    String name,
    String phone,
    Long departmentId,
    List<Long> roleIds) {
  /** 避免日志输出个人信息。 */
  @Override
  public String toString() {
    return "UserResult[已隐藏]";
  }
}
