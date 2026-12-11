package com.rbac2.unified.service.fullpower.application.app;

import com.rbac2.unified.service.fullpower.domain.app.ApplicationRepository;
import com.rbac2.unified.service.fullpower.domain.app.ApplicationRepository.Listing;
import com.rbac2.unified.service.fullpower.domain.app.ApplicationRepository.State;
import com.rbac2.unified.service.fullpower.domain.app.ManagedApplication;
import com.rbac2.unified.service.fullpower.domain.app.ManagedApplication.PermissionView;
import com.rbac2.unified.service.fullpower.domain.app.ManagedApplication.Tree;
import com.rbac2.unified.service.fullpower.domain.auth.AccountAccess;
import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationChanges;
import com.rbac2.unified.service.port.api.result.ApiResult;
import com.rbac2.unified.service.port.app.ApplicationUseCase;
import com.rbac2.unified.service.port.app.command.CreateApplicationCommand;
import com.rbac2.unified.service.port.app.command.UpdateApplicationCommand;
import com.rbac2.unified.service.port.app.query.ListApplicationsQuery;
import com.rbac2.unified.service.port.app.result.ApplicationPermissionsResult;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.permission.command.CreatePermissionCommand;
import com.rbac2.unified.service.port.permission.command.UpdatePermissionCommand;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.Endpoint;
import com.rbac2.unified.service.port.permission.result.MenuNodeResult;
import com.rbac2.unified.service.port.permission.result.PermissionRefResult;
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
  private final ApplicationRepository applications;
  private final ApplicationCatalogService catalog;
  private final AuthorizationChanges constraints;
  private final OperationLogWriter audit;

  @Override
  public PageResult<ApplicationResult> list(SessionUser actor, ListApplicationsQuery query) {
    AccountAccess.requireTotalAdministrator(actor);
    Listing applicationsPage = applications.list(query.page(), query.pageSize());
    return new PageResult<>(applicationsPage.applications().stream().map(this::view).toList(),
        query.page(), query.pageSize(), applicationsPage.total());
  }

  @Override
  @Transactional
  public ApplicationResult create(SessionUser actor, CreateApplicationCommand request) {
    AccountAccess.requireTotalAdministrator(actor);
    return view(ManagedApplication.register(actor, request.getName(), request.getCode(), applications, audit));
  }

  @Override
  @Transactional
  public ApplicationResult rename(SessionUser actor, long id, UpdateApplicationCommand request) {
    AccountAccess.requireTotalAdministrator(actor);
    constraints.lockChanges();
    return view(catalog.load(id, "应用不存在。").update(actor, request.name(), request.status()));
  }

  @Override
  public ApplicationPermissionsResult permissionTree(SessionUser actor, long id) {
    AccountAccess.requireTotalAdministrator(actor);
    Tree tree = catalog.load(id, "应用不存在。").tree();
    return new ApplicationPermissionsResult(id, tree.app().name(), tree.menus().stream().map(menu -> {
      PermissionView item = menu.permission();
      return new MenuNodeResult(item.permission().id(), item.permission().name(), item.permission().code(),
          menu.buttons().stream().map(this::permissionRef).toList(), item.permission().status(), item.available());
    }).toList(), tree.app().status(), tree.login() == null ? null : permissionView(id, tree.login()));
  }

  @Override
  @Transactional
  public PermissionResult createPermission(SessionUser actor, long id, CreatePermissionCommand request) {
    AccountAccess.requireTotalAdministrator(actor);
    constraints.lockChanges();
    return permissionView(id, catalog.load(id, "应用不存在。").addPermission(actor, request.getName(),
        request.getCode(), request.getType(), request.getParentId(), request.getApiIds()));
  }

  @Override
  @Transactional
  public PermissionResult updatePermission(SessionUser actor, long id, long permission,
      UpdatePermissionCommand request) {
    AccountAccess.requireTotalAdministrator(actor);
    constraints.lockChanges();
    return permissionView(id, catalog.load(id, "应用不存在。").updatePermission(actor, permission,
        request.getName(), request.getCode(), request.getStatus(), request.getApiIds()));
  }

  @Override
  public PermissionResult getPermission(SessionUser actor, long id, long permission) {
    AccountAccess.requireTotalAdministrator(actor);
    return permissionView(id, catalog.load(id, "权限不存在。").permission(permission));
  }

  private ApplicationResult view(State application) {
    return new ApplicationResult(application.id(), application.name(), application.code(), application.status());
  }

  private PermissionRefResult permissionRef(PermissionView view) {
    ApplicationRepository.Permission permission = view.permission();
    return new PermissionRefResult(permission.id(), permission.name(), permission.code(),
        permission.status(), view.available());
  }

  private PermissionResult permissionView(long app, PermissionView view) {
    ApplicationRepository.Permission permission = view.permission();
    return new PermissionResult(permission.id(), app, permission.name(), permission.code(), permission.type(),
        permission.parentId(), view.routes().stream().map(route -> new ApiResult(
            route.id(), app, route.operationId(), route.method(), route.path(), route.permissionIds())).toList(),
        permission.status(), view.available(), "LOGIN".equals(permission.type()) ? Endpoint.login() : null);
  }
}
