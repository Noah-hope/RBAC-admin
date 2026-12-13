package com.rbac2.unified.service.fullpower.application.auth;

import com.rbac2.unified.service.fullpower.application.role.RoleCatalogService;
import com.rbac2.unified.service.fullpower.domain.model.AccountAccess.Personal;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.query.ApplicationAccessQuery;
import com.rbac2.unified.service.port.auth.result.ApplicationAccessResult;
import com.rbac2.unified.service.port.auth.result.CurrentUserResult;
import com.rbac2.unified.service.port.permission.result.MyPermissionsResult;
import com.rbac2.unified.service.port.shared.result.ApiCheckResult;
import com.rbac2.unified.service.port.shared.result.PermissionCheckResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 将领域授权快照映射到共享权限检查和本人权限视图。 */
@Service
@Primary
@Profile("fullpower")
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class FullPowerPermissionCheckService implements PermissionCheckUseCase {
  private final AccessCatalogService catalog;
  private final RoleCatalogService roles;

  /** 查询当前应用的账号信息。 */
  @Override
  public CurrentUserResult current(SessionUser actor, String code) {
    return catalog.toResult(actor, catalog.access(actor.id()).current(code));
  }

  /** 检查指定权限码。 */
  @Override
  public PermissionCheckResult checkPermission(long user, String code, String permission) {
    return catalog.toResult(catalog.access(user).checkPermission(code, permission));
  }

  /** 检查目标接口授权。 */
  @Override
  public ApiCheckResult checkApi(long user, String code, String operation) {
    return catalog.toResult(operation, catalog.access(user).checkApi(code, operation));
  }

  /** 验证对管理接口的访问权。 */
  @Override
  public void requireManagementApi(long user, String method, String path) {
    catalog.access(user).requireManagementApi(method, path);
  }

  /** 查询应用准入和接口预览。 */
  @Override
  public ApplicationAccessResult applicationAccess(long user, ApplicationAccessQuery query) {
    return catalog.toResult(catalog.access(user).preview(query.applicationCode(), query.operationId(),
        query.page(), query.pageSize()), query);
  }

  /** 查询本人权限及来源。 */
  @Override
  public MyPermissionsResult mine(long user) {
    Personal personal = catalog.access(user).mine();
    return catalog.toResult(personal, roles.toResult(personal.authorization()));
  }
}
