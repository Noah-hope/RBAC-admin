package com.rbac2.unified.service.ddd.permission;

import com.rbac2.unified.service.ddd.application.app.PermissionCatalogQueryService;
import com.rbac2.unified.service.port.permission.PermissionCatalogUseCase;
import com.rbac2.unified.service.port.permission.result.PermissionCatalogResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.call;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.operator;
import static com.rbac2.unified.service.ddd.shared.DddResponses.permissionCatalog;

/** 接入 DDD 业务用例，保持 PermissionCatalogUseCase 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddPermissionCatalogService implements PermissionCatalogUseCase {

  private final PermissionCatalogQueryService permissions;

  /** {@inheritDoc} */
  @Override
  public PermissionCatalogResult catalog(SessionUser actor) {
    return call(() -> permissionCatalog(permissions.catalog(operator(actor))));
  }
}
