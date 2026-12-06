package com.rbac.rbac1unified.service.ddd;

import static com.rbac.rbac1unified.service.ddd.DddBoundary.call;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.operator;
import static com.rbac.rbac1unified.service.ddd.DddResponses.permissionCatalog;

import com.rbac.rbac1unified.service.PermissionCatalogService;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.service.ddd.application.app.PermissionCatalogQueryService;
import com.rbac.rbac1unified.vo.PermissionCatalogVO;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 接入 DDD 业务用例，保持 PermissionCatalogService 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddPermissionCatalogService implements PermissionCatalogService {

  private final PermissionCatalogQueryService permissions;

  /** {@inheritDoc} */
  @Override
  public PermissionCatalogVO catalog(SessionUser actor) {
    return call(() -> permissionCatalog(permissions.catalog(operator(actor))));
  }
}
