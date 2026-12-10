package com.rbac.rbac1unified.service.ddd;

import static com.rbac.rbac1unified.service.ddd.DddBoundary.call;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.operator;
import static com.rbac.rbac1unified.service.ddd.DddResponses.application;
import static com.rbac.rbac1unified.service.ddd.DddResponses.applicationPermissions;
import static com.rbac.rbac1unified.service.ddd.DddResponses.page;
import static com.rbac.rbac1unified.service.ddd.DddResponses.permission;

import com.rbac.rbac1unified.dto.ApplicationCreateDTO;
import com.rbac.rbac1unified.dto.ApplicationRenameDTO;
import com.rbac.rbac1unified.dto.PermissionCreateDTO;
import com.rbac.rbac1unified.dto.PermissionUpdateDTO;
import com.rbac.rbac1unified.service.ApplicationService;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.service.ddd.application.app.BusinessApplicationService;
import com.rbac.rbac1unified.service.ddd.application.app.PermissionApplicationService;
import com.rbac.rbac1unified.service.ddd.application.app.PermissionCreateCommand;
import com.rbac.rbac1unified.service.ddd.application.app.PermissionUpdateCommand;
import com.rbac.rbac1unified.service.ddd.domain.permission.PermissionType;
import com.rbac.rbac1unified.service.ddd.domain.shared.ResourceStatus;
import com.rbac.rbac1unified.vo.ApplicationPermissionsVO;
import com.rbac.rbac1unified.vo.ApplicationVO;
import com.rbac.rbac1unified.vo.PageVO;
import com.rbac.rbac1unified.vo.PermissionVO;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 接入 DDD 业务用例，保持 ApplicationService 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddApplicationService implements ApplicationService {

  private final BusinessApplicationService applications;
  private final PermissionApplicationService permissions;

  /** {@inheritDoc} */
  @Override
  public PageVO<ApplicationVO> list(SessionUser actor, int page, int pageSize) {
    return call(() -> page(applications.list(operator(actor), page, pageSize), DddResponses::application));
  }

  /** {@inheritDoc} */
  @Override
  public ApplicationVO create(SessionUser actor, ApplicationCreateDTO request) {
    return call(() -> application(applications.create(operator(actor), request.getName(), request.getCode())));
  }

  /** {@inheritDoc} */
  @Override
  public ApplicationVO rename(SessionUser actor, long applicationId, ApplicationRenameDTO request) {
    return call(() -> application(applications.rename(operator(actor), applicationId, request.name(),
        request.status() == null ? null : ResourceStatus.valueOf(request.status()))));
  }

  /** {@inheritDoc} */
  @Override
  public ApplicationPermissionsVO permissionTree(SessionUser actor, long applicationId) {
    return call(() -> applicationPermissions(permissions.tree(operator(actor), applicationId)));
  }

  /** {@inheritDoc} */
  @Override
  public PermissionVO createPermission(
      SessionUser actor, long applicationId, PermissionCreateDTO request) {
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
  public PermissionVO updatePermission(
      SessionUser actor, long applicationId, long permissionId, PermissionUpdateDTO request) {
    PermissionUpdateCommand command =
        new PermissionUpdateCommand(
            request.getName(),
            request.getCode(),
            request.getApiIds(), request.getStatus() == null ? null : ResourceStatus.valueOf(request.getStatus()));
    return call(() -> permission(permissions.update(operator(actor), applicationId, permissionId, command)));
  }

  /** {@inheritDoc} */
  @Override
  public PermissionVO getPermission(SessionUser actor, long app, long id) {
    return call(() -> permission(permissions.get(operator(actor), app, id)));
  }
}
