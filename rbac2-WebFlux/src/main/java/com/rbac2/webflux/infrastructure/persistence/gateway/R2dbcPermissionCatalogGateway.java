package com.rbac2.webflux.infrastructure.persistence.gateway;

import com.rbac2.webflux.infrastructure.persistence.repository.ApplicationR2dbcRepository;
import com.rbac2.webflux.infrastructure.persistence.repository.PermissionR2dbcRepository;
import com.rbac2.webflux.service.fullpower.domain.gateway.PermissionCatalogGateway;
import com.rbac2.webflux.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.webflux.service.fullpower.domain.model.Permission;
import com.rbac2.webflux.service.fullpower.domain.model.PermissionCatalog;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/** 从应用与权限两类数据还原目标应用的权限目录。 */
@Repository
@RequiredArgsConstructor
public class R2dbcPermissionCatalogGateway implements PermissionCatalogGateway {
  private final ApplicationR2dbcRepository application;
  private final PermissionR2dbcRepository permission;

  /** 保留原始状态及菜单归属。 */
  @Override
  public Mono<PermissionCatalog> load(String applicationCode) {
    return application.findByCode(applicationCode)
        .map(row -> new BusinessApplication(row.id(), row.code(), row.status()))
        .flatMap(this::loadPermissions);
  }

  private Mono<PermissionCatalog> loadPermissions(BusinessApplication app) {
    return permission.findByApplicationId(app.id())
        .map(row -> new Permission(row.id(), row.applicationId(), row.parentId(), row.code(), row.status()))
        .collectList()
        .map(permissions -> new PermissionCatalog(app, permissions));
  }
}
