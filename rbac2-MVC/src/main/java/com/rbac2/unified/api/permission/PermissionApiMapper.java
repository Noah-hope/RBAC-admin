package com.rbac2.unified.api.permission;

import com.rbac2.unified.api.permission.dto.ConfigurePermissionDTO;
import com.rbac2.unified.api.permission.vo.PermissionVO;
import com.rbac2.unified.service.port.permission.command.ConfigurePermissionCommand;
import com.rbac2.unified.service.port.permission.result.PermissionResult;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 权限模块的请求与响应映射。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PermissionApiMapper {

  /** 将请求转换为权限配置命令。 */
  public static ConfigurePermissionCommand toCommand(ConfigurePermissionDTO input) {
    return new ConfigurePermissionCommand(
        input.name(), input.code(), input.type(), input.parentId(), input.apiIds());
  }

  /** 将用例结果转换为响应。 */
  public static PermissionVO toVO(PermissionResult result) {
    return new PermissionVO(
        result.id(),
        result.status(),
        result.applicationId(),
        result.name(),
        result.code(),
        result.type(),
        result.parentId(),
        result.apiIds());
  }
}
