package com.rbac2.unified.service.fullpower.application.permission;

import com.rbac2.unified.service.fullpower.domain.model.Permission;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.permission.PermissionUseCase;
import com.rbac2.unified.service.port.permission.command.ConfigurePermissionCommand;
import com.rbac2.unified.service.port.permission.result.PermissionResult;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 权限及接口关联的事务入口。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
public class FullPowerPermissionApplicationService implements PermissionUseCase {

  private final PermissionCatalogService catalog;

  /** 返回指定应用的权限树节点和关联接口标识。 */
  @Override
  public List<PermissionResult> listPermissions(Long applicationId) {
    return catalog.listPermissions(applicationId);
  }

  /** 查询应用内权限详情。 */
  @Override
  public PermissionResult getPermission(Long applicationId, Long permissionId) {
    return catalog.getPermission(applicationId, permissionId);
  }

  /** 创建权限并同步接口关联，新权限尚未授予任何角色。 */
  @Override
  @Transactional
  public PermissionResult createPermission(Long applicationId, ConfigurePermissionCommand command) {
    return catalog.toResult(catalog.createPermission(applicationId, command));
  }

  /** 修改权限，所属菜单发生变化时重新检查已有授权。 */
  @Override
  @Transactional
  public PermissionResult updatePermission(Long applicationId, Long permissionId, ConfigurePermissionCommand command) {
    Permission permission = catalog.load(applicationId, permissionId);
    return catalog.toResult(permission.update(command.name(), command.code(), command.type(),
        command.parentId(), command.apiIds()));
  }

  /** 校验启停后的有效权限。 */
  @Override
  @Transactional
  public PermissionResult changePermissionStatus(Long applicationId, Long permissionId, ResourceStatus status) {
    return catalog.toResult(catalog.load(applicationId, permissionId).changeStatus(status));
  }

  /** 由权限聚合检查引用后删除。 */
  @Override
  @Transactional
  public void deletePermission(Long applicationId, Long permissionId) {
    catalog.load(applicationId, permissionId).delete();
  }
}
