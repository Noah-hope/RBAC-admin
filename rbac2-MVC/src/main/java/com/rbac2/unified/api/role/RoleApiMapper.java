package com.rbac2.unified.api.role;

import com.rbac2.unified.api.role.dto.ConfigureRoleDTO;
import com.rbac2.unified.api.role.vo.RoleAuthorizationVO;
import com.rbac2.unified.api.role.vo.RoleVO;
import com.rbac2.unified.api.shared.PermissionGrantApiMapper;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.port.role.query.ListRolesQuery;
import com.rbac2.unified.service.port.role.result.RoleAuthorizationResult;
import com.rbac2.unified.service.port.role.result.RoleResult;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 角色模块的请求与响应映射。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RoleApiMapper {

  /** 组装查询条件。 */
  public static ListRolesQuery toListRolesQuery(
      String keyword, ResourceStatus status, long page, int pageSize) {
    return new ListRolesQuery(keyword, status, page, pageSize);
  }

  /** 将请求转换为角色配置命令。 */
  public static ConfigureRoleCommand toCommand(ConfigureRoleDTO input) {
    return new ConfigureRoleCommand(
        input.name(), input.description(), input.parentRoleIds(), input.permissionIds());
  }

  /** 将用例结果转换为响应。 */
  public static RoleAuthorizationVO toVO(RoleAuthorizationResult result) {
    return new RoleAuthorizationVO(
        result.permissions().stream().map(PermissionGrantApiMapper::toVO).toList());
  }

  /** 将用例结果转换为响应。 */
  public static RoleVO toVO(RoleResult result) {
    return new RoleVO(
        result.id(),
        result.status(),
        result.name(),
        result.description(),
        result.parentRoleIds(),
        result.permissionIds());
  }
}
