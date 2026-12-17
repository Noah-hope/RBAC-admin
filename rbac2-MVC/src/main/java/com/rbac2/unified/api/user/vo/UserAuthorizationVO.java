package com.rbac2.unified.api.user.vo;

import com.rbac2.unified.api.shared.vo.PermissionGrantVO;
import java.util.List;

/** 用户或本人的角色授予情况与权限来源。 */
public record UserAuthorizationVO(
    List<AssignedRole> roles,
    List<PermissionGrantVO> permissions) {
  /** 用户角色及来源。 */
  public record AssignedRole(Long roleId, String roleName, boolean direct, boolean inherited, boolean effective, boolean inheritedEffective) {
  }
}
