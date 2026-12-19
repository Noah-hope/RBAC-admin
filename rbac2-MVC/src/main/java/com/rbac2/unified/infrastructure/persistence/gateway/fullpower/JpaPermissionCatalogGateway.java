package com.rbac2.unified.infrastructure.persistence.gateway.fullpower;

import com.rbac2.unified.service.fullpower.domain.gateway.PermissionCatalogGateway;
import com.rbac2.unified.service.fullpower.domain.model.PermissionCatalog;
import com.rbac2.unified.service.fullpower.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.fullpower.domain.repository.PermissionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/** 从 FullPower 的权限和应用仓储加载完整权限目录。 */
@Repository("fullpowerPermissionCatalogGateway")
@RequiredArgsConstructor
public class JpaPermissionCatalogGateway implements PermissionCatalogGateway {
  private final PermissionRepository permissions;
  private final BusinessApplicationRepository applications;

  @Override
  public PermissionCatalog loadAll() {
    return PermissionCatalog.forApplications(permissions.findAll(), applications.findAll());
  }
}
