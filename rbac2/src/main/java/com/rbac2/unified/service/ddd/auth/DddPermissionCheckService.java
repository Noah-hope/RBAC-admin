package com.rbac2.unified.service.ddd.auth;

import com.rbac2.unified.service.ddd.application.auth.AccessApplicationService;
import com.rbac2.unified.service.ddd.application.auth.AuthorizationDetailsQuery;
import com.rbac2.unified.service.ddd.application.auth.MyPermissionQueryService;
import com.rbac2.unified.service.ddd.shared.DddResponses;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.query.ApplicationAccessQuery;
import com.rbac2.unified.service.port.auth.result.CurrentUserResult;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult;
import com.rbac2.unified.service.port.permission.result.MyPermissionsResult;
import com.rbac2.unified.service.port.shared.result.ApiCheckResult;
import com.rbac2.unified.service.port.shared.result.PermissionCheckResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.call;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.operator;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.run;
import static com.rbac2.unified.service.ddd.shared.DddResponses.apiCheck;
import static com.rbac2.unified.service.ddd.shared.DddResponses.currentUser;
import static com.rbac2.unified.service.ddd.shared.DddResponses.myPermissions;
import static com.rbac2.unified.service.ddd.shared.DddResponses.permissionCheck;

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
  public MyPermissionsResult mine(long userId) {
    return call(() -> {
      MyPermissionsResult existing = myPermissions(permissions.mine(userId));
      return new MyPermissionsResult(existing.businessRoles(), existing.applications(),
          DddResponses.authorization(details.mine(userId)));
    });
  }

  /** {@inheritDoc} */
  @Override
  public CurrentUserResult current(SessionUser actor, String code) {
    return call(() -> currentUser(access.currentUser(operator(actor), code)));
  }

  /** {@inheritDoc} */
  @Override
  public PermissionCheckResult checkPermission(long user, String app, String code) {
    return call(() -> permissionCheck(access.checkPermission(user, app, code)));
  }

  /** {@inheritDoc} */
  @Override
  public ApiCheckResult checkApi(long user, String app, String operation) {
    return call(() -> apiCheck(access.checkApi(user, app, operation)));
  }

  /** 返回应用级登录资格及接口预览。 */
  @Override
  public AuthorizationResult.Access applicationAccess(long userId, ApplicationAccessQuery query) {
    String code = query.applicationCode();
    String operationId = query.operationId();
    int page = query.page();
    int pageSize = query.pageSize();
    return call(() -> DddResponses.access(details.access(userId, code, operationId, page, pageSize)));
  }

  /** {@inheritDoc} */
  @Override
  public void requireManagementApi(long user, String method, String path) {
    run(() -> access.requireManagementApi(user, method, path));
  }
}
