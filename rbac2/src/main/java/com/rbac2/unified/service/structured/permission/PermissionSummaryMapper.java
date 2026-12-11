package com.rbac2.unified.service.structured.permission;

import com.rbac2.unified.infrastructure.persistence.entity.Permission;
import com.rbac2.unified.service.port.request.result.PermissionSummaryResult;

/** 将持久化记录映射为目录和申请用例共用的权限摘要。 */
public final class PermissionSummaryMapper {

  private PermissionSummaryMapper() {}

  /** 转换权限记录，保留所属应用和父菜单。 */
  public static PermissionSummaryResult toResult(Permission permission) {
    return new PermissionSummaryResult(permission.getId(), permission.getApplicationId(),
        permission.getName(), permission.getCode(), permission.getType(), permission.getParentId());
  }
}
