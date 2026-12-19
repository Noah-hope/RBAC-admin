package com.rbac2.unified.infrastructure.persistence.gateway.ddd;

import com.rbac2.unified.service.ddd.domain.gateway.PermissionCatalogGateway;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/** 从 DDD 的权限和应用仓储加载完整权限目录。 */
@Repository("dddPermissionCatalogGateway")
@RequiredArgsConstructor
public class JpaPermissionCatalogGateway implements PermissionCatalogGateway {
  private final PermissionRepository permissions;
  private final BusinessApplicationRepository applications;

  /** 装配权限和应用状态，停用配置也交给领域模型。 */
  @Override
  public PermissionCatalog loadAll() {
    return PermissionCatalog.forApplications(permissions.findAll(), applications.findAll());
  }
}
