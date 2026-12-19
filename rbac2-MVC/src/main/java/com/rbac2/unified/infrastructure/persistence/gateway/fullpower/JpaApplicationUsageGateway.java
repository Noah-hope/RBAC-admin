package com.rbac2.unified.infrastructure.persistence.gateway.fullpower;

import com.rbac2.unified.infrastructure.persistence.repository.ApiJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.PermissionJpaRepository;
import com.rbac2.unified.service.fullpower.domain.gateway.ApplicationUsageGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/** 通过共享 JPA 仓储查询应用的跨聚合引用。 */
@Repository
@RequiredArgsConstructor
public class JpaApplicationUsageGateway implements ApplicationUsageGateway {
  private final PermissionJpaRepository permission;
  private final ApiJpaRepository api;

  @Override
  public boolean hasPermissions(Long applicationId) {
    return permission.existsByApplicationId(applicationId);
  }

  @Override
  public boolean hasApis(Long applicationId) {
    return api.existsByApplicationId(applicationId);
  }
}
