package com.rbac2.unified.service.ddd.app;

import com.rbac2.unified.service.ddd.application.app.BusinessApplicationService;
import com.rbac2.unified.service.ddd.application.app.PermissionApplicationService;
import com.rbac2.unified.service.ddd.application.app.PermissionCreateCommand;
import com.rbac2.unified.service.ddd.application.app.PermissionUpdateCommand;
import com.rbac2.unified.service.ddd.domain.permission.PermissionType;
import com.rbac2.unified.service.ddd.domain.shared.ResourceStatus;
import com.rbac2.unified.service.ddd.shared.DddResponses;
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
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.call;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.operator;
import static com.rbac2.unified.service.ddd.shared.DddResponses.application;
import static com.rbac2.unified.service.ddd.shared.DddResponses.applicationPermissions;
import static com.rbac2.unified.service.ddd.shared.DddResponses.page;
import static com.rbac2.unified.service.ddd.shared.DddResponses.permission;

/** 接入 DDD 业务用例，保持 ApplicationUseCase 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddApplicationService implements ApplicationUseCase {

  private final BusinessApplicationService applications;
  private final PermissionApplicationService permissions;

  /** {@inheritDoc} */
  @Override
  public PageResult<ApplicationResult> list(SessionUser actor, ListApplicationsQuery query) {
    int page = query.page();
    int pageSize = query.pageSize();
    return call(() -> page(applications.list(operator(actor), page, pageSize), DddResponses::application));
  }

  /** {@inheritDoc} */
  @Override
  public ApplicationResult create(SessionUser actor, CreateApplicationCommand request) {
    return call(() -> application(applications.create(operator(actor), request.getName(), request.getCode())));
  }

  /** {@inheritDoc} */
  @Override
  public ApplicationResult rename(SessionUser actor, long applicationId, UpdateApplicationCommand request) {
    return call(() -> application(applications.rename(operator(actor), applicationId, request.name(),
        request.status() == null ? null : ResourceStatus.valueOf(request.status()))));
  }

  /** {@inheritDoc} */
  @Override
  public ApplicationPermissionsResult permissionTree(SessionUser actor, long applicationId) {
    return call(() -> applicationPermissions(permissions.tree(operator(actor), applicationId)));
  }

  /** {@inheritDoc} */
  @Override
  public PermissionResult createPermission(
      SessionUser actor, long applicationId, CreatePermissionCommand request) {
    PermissionCreateCommand command =
        new PermissionCreateCommand(
            request.getName(),
            request.getCode(),
            PermissionType.valueOf(request.getType()),
            request.getParentId(),
            request.getApiIds() == null ? List.of() : request.getApiIds());
    return call(() -> permission(permissions.create(operator(actor), applicationId, command)));
  }

  /** {@inheritDoc} */
  @Override
  public PermissionResult updatePermission(
      SessionUser actor, long applicationId, long permissionId, UpdatePermissionCommand request) {
    PermissionUpdateCommand command =
        new PermissionUpdateCommand(
            request.getName(),
            request.getCode(),
            request.getApiIds(), request.getStatus() == null ? null : ResourceStatus.valueOf(request.getStatus()));
    return call(() -> permission(permissions.update(operator(actor), applicationId, permissionId, command)));
  }

  /** {@inheritDoc} */
  @Override
  public PermissionResult getPermission(SessionUser actor, long app, long id) {
    return call(() -> permission(permissions.get(operator(actor), app, id)));
  }
}
