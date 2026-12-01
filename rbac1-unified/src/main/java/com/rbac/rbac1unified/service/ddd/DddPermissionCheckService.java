package com.rbac.rbac1unified.service.ddd;

import static com.rbac.rbac1unified.service.ddd.DddBoundary.call;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.operator;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.run;
import static com.rbac.rbac1unified.service.ddd.DddResponses.apiCheck;
import static com.rbac.rbac1unified.service.ddd.DddResponses.currentUser;
import static com.rbac.rbac1unified.service.ddd.DddResponses.myPermissions;
import static com.rbac.rbac1unified.service.ddd.DddResponses.permissionCheck;

import com.rbac.rbac1unified.service.PermissionCheckService;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.service.ddd.application.auth.AccessApplicationService;
import com.rbac.rbac1unified.service.ddd.application.auth.MyPermissionQueryService;
import com.rbac.rbac1unified.vo.ApiCheckVO;
import com.rbac.rbac1unified.vo.CurrentUserVO;
import com.rbac.rbac1unified.vo.MyPermissionsVO;
import com.rbac.rbac1unified.vo.PermissionCheckVO;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 接入 DDD 业务用例，保持 PermissionCheckService 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddPermissionCheckService implements PermissionCheckService {

  private final AccessApplicationService access;
  private final MyPermissionQueryService permissions;

  /** {@inheritDoc} */
  @Override
  public MyPermissionsVO mine(long userId) {
    return call(() -> myPermissions(permissions.mine(userId)));
  }

  /** {@inheritDoc} */
  @Override
  public CurrentUserVO current(SessionUser actor, String code) {
    return call(() -> currentUser(access.currentUser(operator(actor), code)));
  }

  /** {@inheritDoc} */
  @Override
  public PermissionCheckVO checkPermission(long user, String app, String code) {
    return call(() -> permissionCheck(access.checkPermission(user, app, code)));
  }

  /** {@inheritDoc} */
  @Override
  public ApiCheckVO checkApi(long user, String app, String operation) {
    return call(() -> apiCheck(access.checkApi(user, app, operation)));
  }

  /** {@inheritDoc} */
  @Override
  public void requireManagementApi(long user, String method, String path) {
    run(() -> access.requireManagementApi(user, method, path));
  }
}
