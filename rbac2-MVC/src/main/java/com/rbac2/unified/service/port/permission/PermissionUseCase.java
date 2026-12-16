package com.rbac2.unified.service.port.permission;

import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.permission.command.ConfigurePermissionCommand;
import com.rbac2.unified.service.port.permission.result.PermissionResult;
import java.util.List;

/** 应用内菜单、按钮权限及 API 关联管理；菜单与独立按钮的 parentId 为 null。 */
public interface PermissionUseCase {

  /** 返回指定应用的全部权限节点。 */
  List<PermissionResult> listPermissions(Long applicationId);

  /** 编码在应用内唯一；按钮可无所属菜单，若指定菜单则须属同一应用。 */
  PermissionResult createPermission(Long applicationId, ConfigurePermissionCommand command);

  /** 查询单个权限及关联的 API ID 列表。 */
  PermissionResult getPermission(Long applicationId, Long permissionId);

  /** 按钮更换所属菜单时，须校验已获权角色能否满足新菜单要求；apiIds 为全量替换。 */
  PermissionResult updatePermission(
      Long applicationId,
      Long permissionId,
      ConfigurePermissionCommand command);

  /** 须未分配给角色、未关联 API 且未被约束引用；删除菜单前还须先删空其下按钮。 */
  void deletePermission(Long applicationId, Long permissionId);

  /** 停用菜单使其下按钮一并失效；重新启用须满足当前授权约束。 */
  PermissionResult changePermissionStatus(
      Long applicationId,
      Long permissionId,
      ResourceStatus status);
}
