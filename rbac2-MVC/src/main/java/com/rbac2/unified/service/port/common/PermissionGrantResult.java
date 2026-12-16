package com.rbac2.unified.service.port.common;

import com.rbac2.unified.service.port.api.RequestMethod;
import java.util.List;

/** 按权限去重的授权明细，保留来源路径和关联接口。未生效项仅用于管理端展示。 */
public record PermissionGrantResult(
    Long permissionId,
    Long applicationId,
    String applicationName,
    String name,
    String code,
    boolean effective,
    List<Source> sources,
    List<AssociatedApi> apis) {

  /**
   * 从起始角色到直接授权角色的一条路径。直接授权时路径只含起始角色 ID。
   * 同一权限只返回一次，生效时保留全部有效路径，不能按来源角色合并不同路径。
   * 管理端展示未生效权限时保留原配置路径，本人查询排除未生效权限。
   */
  public record Source(Long roleId, String roleName, List<Long> rolePath) {
  }

  /** 权限关联的接口标识、请求方法与路径模板。 */
  public record AssociatedApi(String operationId, RequestMethod httpMethod, String path) {
  }
}
