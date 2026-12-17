package com.rbac2.unified.api.shared.vo;

import com.rbac2.unified.service.port.common.RequestMethod;
import java.util.List;

/** 按权限去重的授权明细，保留来源路径和关联接口。 */
public record PermissionGrantVO(
    Long permissionId,
    Long applicationId,
    String applicationName,
    String name,
    String code,
    boolean effective,
    List<Source> sources,
    List<AssociatedApi> apis) {
  /** 授权来源路径。 */
  public record Source(Long roleId, String roleName, List<Long> rolePath) {
  }

  /** 关联接口。 */
  public record AssociatedApi(String operationId, RequestMethod httpMethod, String path) {
  }
}
