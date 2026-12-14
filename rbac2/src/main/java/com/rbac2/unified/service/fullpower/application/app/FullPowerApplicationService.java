package com.rbac2.unified.service.fullpower.application.app;

import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.unified.service.port.app.ApplicationUseCase;
import com.rbac2.unified.service.port.app.command.CreateApplicationCommand;
import com.rbac2.unified.service.port.app.command.UpdateApplicationCommand;
import com.rbac2.unified.service.port.app.query.ListApplicationsQuery;
import com.rbac2.unified.service.port.app.result.ApplicationPermissionsResult;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import com.rbac2.unified.service.port.permission.command.CreatePermissionCommand;
import com.rbac2.unified.service.port.permission.command.UpdatePermissionCommand;
import com.rbac2.unified.service.port.permission.result.PermissionResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 应用和权限管理入口，负责读写事务及共享结果转换。 */
@Service
@Primary
@Profile("fullpower")
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FullPowerApplicationService implements ApplicationUseCase {
  private final ApplicationCatalogService catalog;

  /** 分页读取应用。 */
  @Override
  public PageResult<ApplicationResult> list(SessionUser actor, ListApplicationsQuery query) {
    BusinessApplication.requireManagement(actor);
    return catalog.list(query);
  }

  /** 登记应用和固定登录权限。 */
  @Override
  @Transactional
  public ApplicationResult create(SessionUser actor, CreateApplicationCommand request) {
    BusinessApplication.requireManagement(actor);
    return catalog.toResult(catalog.draft(request.getName(), request.getCode()).register(actor));
  }

  /** 修改应用名称或状态。 */
  @Override
  @Transactional
  public ApplicationResult update(SessionUser actor, long id, UpdateApplicationCommand request) {
    BusinessApplication.requireManagement(actor);
    return catalog.toResult(catalog.forChange(id).update(actor, request.name(), request.status()));
  }

  /** 读取应用权限树。 */
  @Override
  public ApplicationPermissionsResult permissionTree(SessionUser actor, long id) {
    BusinessApplication.requireManagement(actor);
    return catalog.toResult(id, catalog.load(id, "应用不存在。").tree());
  }

  /** 登记菜单或按钮权限。 */
  @Override
  @Transactional
  public PermissionResult createPermission(SessionUser actor, long id, CreatePermissionCommand request) {
    BusinessApplication.requireManagement(actor);
    return catalog.permissionView(id, catalog.forChange(id).addPermission(actor, catalog.permission(id,
        request.getName(), request.getCode(), request.getType(), request.getParentId(), request.getApiIds())));
  }

  /** 修改权限和接口关联。 */
  @Override
  @Transactional
  public PermissionResult updatePermission(SessionUser actor, long id, long permission,
      UpdatePermissionCommand request) {
    BusinessApplication.requireManagement(actor);
    return catalog.permissionView(id, catalog.forChange(id).updatePermission(actor, permission,
        request.getName(), request.getCode(), request.getStatus(), request.getApiIds()));
  }

  /** 查询应用内的权限详情。 */
  @Override
  public PermissionResult getPermission(SessionUser actor, long id, long permission) {
    BusinessApplication.requireManagement(actor);
    return catalog.permissionView(id, catalog.load(id, "权限不存在。").permission(permission));
  }
}
