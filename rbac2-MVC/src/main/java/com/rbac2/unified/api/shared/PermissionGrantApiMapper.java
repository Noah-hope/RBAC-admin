package com.rbac2.unified.api.shared;

import com.rbac2.unified.api.shared.vo.PermissionGrantVO;
import com.rbac2.unified.service.port.common.PermissionGrantResult;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 用户与角色共用的权限来源映射。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PermissionGrantApiMapper {

  /** 将用例结果转换为响应。 */
  public static PermissionGrantVO toVO(PermissionGrantResult result) {
    return new PermissionGrantVO(
        result.permissionId(),
        result.applicationId(),
        result.applicationName(),
        result.name(),
        result.code(),
        result.effective(),
        result.sources().stream().map(item -> new PermissionGrantVO.Source(
            item.roleId(), item.roleName(), item.rolePath())).toList(),
        result.apis().stream().map(item -> new PermissionGrantVO.AssociatedApi(
            item.operationId(), item.httpMethod(), item.path())).toList());
  }
}
