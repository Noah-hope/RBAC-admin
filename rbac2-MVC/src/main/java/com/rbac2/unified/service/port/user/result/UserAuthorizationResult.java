package com.rbac2.unified.service.port.user.result;

import com.rbac2.unified.service.port.common.PermissionGrantResult;
import java.util.List;

/** 用户或本人的角色授予情况与权限来源。 */
public record UserAuthorizationResult(
    List<AssignedRole> roles,
    List<PermissionGrantResult> permissions) {

  /** 可同时直接持有和继承。effective 表示总体生效，inheritedEffective 仅表示继承途径生效。 */
  public record AssignedRole(
      Long roleId,
      String roleName,
      boolean direct,
      boolean inherited,
      boolean effective,
      boolean inheritedEffective) {
  }
}
