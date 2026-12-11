package com.rbac2.unified.api.role;

import com.rbac2.unified.api.permission.PermissionApiMapper;
import com.rbac2.unified.api.role.dto.RoleDTO;
import com.rbac2.unified.api.role.vo.EffectivePermissionVO;
import com.rbac2.unified.api.role.vo.RoleApplicationSummaryVO;
import com.rbac2.unified.api.role.vo.RoleDetailsVO;
import com.rbac2.unified.api.role.vo.RoleRefVO;
import com.rbac2.unified.api.role.vo.RoleSummaryVO;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.port.role.result.EffectivePermissionResult;
import com.rbac2.unified.service.port.role.result.RoleApplicationSummaryResult;
import com.rbac2.unified.service.port.role.result.RoleDetailsResult;
import com.rbac2.unified.service.port.role.result.RoleRefResult;
import com.rbac2.unified.service.port.role.result.RoleSummaryResult;
import java.util.List;
import java.util.function.Function;

/** 在 HTTP 接口模型与共用业务契约之间转换。 */
public final class RoleApiMapper {

  private RoleApiMapper() {}

  /** 将已校验的请求转换为ConfigureRole用例命令。 */
  public static ConfigureRoleCommand toCommand(RoleDTO request) {
    if (request == null) {
      return null;
    }
    return new ConfigureRoleCommand(
        request.getName(),
        request.getDescription(),
        request.getPermissionIds(),
        request.getInheritedRoleIds());
  }

  /** 将EffectivePermission用例结果转换为 HTTP 响应。 */
  public static EffectivePermissionVO toVO(EffectivePermissionResult result) {
    if (result == null) {
      return null;
    }
    return new EffectivePermissionVO(
        result.id(),
        result.applicationId(),
        result.name(),
        result.code(),
        result.type(),
        result.parentId(),
        result.acquisition(),
        mapList(result.sourceRoles(), item -> toVO(item)));
  }

  /** 将RoleApplicationSummary用例结果转换为 HTTP 响应。 */
  public static RoleApplicationSummaryVO toVO(RoleApplicationSummaryResult result) {
    if (result == null) {
      return null;
    }
    return new RoleApplicationSummaryVO(
        result.applicationId(),
        result.applicationName(),
        result.permissionCount());
  }

  /** 将RoleDetails用例结果转换为 HTTP 响应。 */
  public static RoleDetailsVO toVO(RoleDetailsResult result) {
    if (result == null) {
      return null;
    }
    return new RoleDetailsVO(
        result.id(),
        result.name(),
        result.description(),
        mapList(result.applications(), item -> toVO(item)),
        result.roleType(),
        mapList(result.inheritedRoles(), item -> toVO(item)),
        mapList(result.inheritedByRoles(), item -> toVO(item)),
        result.directPermissionCount(),
        result.effectivePermissionCount(),
        result.permissionIds(),
        mapList(result.effectivePermissions(), item -> toVO(item)),
        result.assignedUserCount(),
        result.status(),
        mapList(result.authorizedApplications(), item -> PermissionApiMapper.toVO(item)));
  }

  /** 将RoleRef用例结果转换为 HTTP 响应。 */
  public static RoleRefVO toVO(RoleRefResult result) {
    if (result == null) {
      return null;
    }
    return new RoleRefVO(
        result.id(),
        result.name());
  }

  /** 将RoleSummary用例结果转换为 HTTP 响应。 */
  public static RoleSummaryVO toVO(RoleSummaryResult result) {
    if (result == null) {
      return null;
    }
    return new RoleSummaryVO(
        result.id(),
        result.name(),
        result.description(),
        mapList(result.applications(), item -> toVO(item)),
        result.roleType(),
        mapList(result.inheritedRoles(), item -> toVO(item)),
        mapList(result.inheritedByRoles(), item -> toVO(item)),
        result.directPermissionCount(),
        result.effectivePermissionCount(),
        result.status());
  }


  /** 映射列表中的对象并保留未提供的可选列表。 */
  private static <R, V> List<V> mapList(List<R> items, Function<R, V> mapper) {
    return items == null ? null : items.stream().map(mapper).toList();
  }

}
