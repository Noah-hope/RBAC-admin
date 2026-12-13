package com.rbac2.unified.service.ddd.auth;

import static com.rbac2.unified.service.ddd.shared.DddBoundary.call;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.operator;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.run;
import static com.rbac2.unified.service.ddd.shared.DddResponses.myPermissions;

import com.rbac2.unified.service.ddd.application.auth.AccessApplicationService;
import com.rbac2.unified.service.ddd.application.auth.AuthorizationDetailsQuery;
import com.rbac2.unified.service.ddd.application.auth.MyPermissionQueryService;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.query.ApplicationAccessQuery;
import com.rbac2.unified.service.port.auth.result.ApplicationAccessResult;
import com.rbac2.unified.service.port.auth.result.CurrentUserResult;
import com.rbac2.unified.service.port.permission.result.MyPermissionsResult;
import com.rbac2.unified.service.port.shared.result.ApiCheckResult;
import com.rbac2.unified.service.port.shared.result.PermissionCheckResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 接入 DDD 业务用例，保持 PermissionCheckUseCase 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddPermissionCheckService implements PermissionCheckUseCase {

  private final AccessApplicationService access;
  private final MyPermissionQueryService permissions;
  private final AuthorizationDetailsQuery details;

  /** {@inheritDoc} */
  @Override
  @Transactional(readOnly = true)
  public MyPermissionsResult mine(long userId) {
    return call(() -> {
      MyPermissionsResult existing = myPermissions(permissions.mine(userId));
      return new MyPermissionsResult(existing.businessRoles(), existing.applications(),
          details.mine(userId));
    });
  }

  /** {@inheritDoc} */
  @Override
  public CurrentUserResult current(SessionUser actor, String code) {
    return call(() -> access.currentUser(operator(actor), code));
  }

  /** {@inheritDoc} */
  @Override
  public PermissionCheckResult checkPermission(long user, String app, String code) {
    return call(() -> access.checkPermission(user, app, code));
  }

  /** {@inheritDoc} */
  @Override
  public ApiCheckResult checkApi(long user, String app, String operation) {
    return call(() -> access.checkApi(user, app, operation));
  }

  /** 返回应用级登录资格及接口预览。 */
  @Override
  public ApplicationAccessResult applicationAccess(long userId, ApplicationAccessQuery query) {
    return call(() -> details.access(userId, query));
  }

  /** {@inheritDoc} */
  @Override
  public void requireManagementApi(long user, String method, String path) {
    run(() -> access.requireManagementApi(user, method, path));
  }
}
