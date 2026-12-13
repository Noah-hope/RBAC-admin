package com.rbac2.unified.service.port.permission.result;

import com.rbac2.unified.service.port.api.result.ApiResult;
import java.util.List;

/**
 * 权限详情的用例结果，含关联的接口。
 *
 * @param id 权限 ID
 * @param applicationId 所属应用 ID
 * @param name 权限名称
 * @param code 权限标识
 * @param type 权限类型：MENU 或 BUTTON
 * @param parentId 按钮所属菜单的 ID，菜单为 null
 * @param apis 关联的接口
 */
public record PermissionResult(
    long id,
    long applicationId,
    String name,
    String code,
    String type,
    Long parentId,
    List<ApiResult> apis, String status, boolean available, AuthorizationResult.Endpoint loginEndpoint) {
  public PermissionResult(long id, long applicationId, String name, String code, String type,
                      Long parentId, List<ApiResult> apis) {
    this(id, applicationId, name, code, type, parentId, apis, "ACTIVE", true, null);
  }
}
