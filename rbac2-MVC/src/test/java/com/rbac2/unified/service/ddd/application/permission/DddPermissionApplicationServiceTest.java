package com.rbac2.unified.service.ddd.application.permission;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaApiRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaAuthorizationRuleRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaBusinessApplicationRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaPermissionRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.gateway.ddd.JpaPermissionCatalogGateway;
import com.rbac2.unified.infrastructure.persistence.gateway.shared.JpaPermissionUsageGateway;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.permission.PermissionUseCaseContract;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** 使用 DDD 领域仓储验证权限用例。 */
@TestPropertySource(properties = {
    "app.backend-strategy=ddd",
    "spring.datasource.url=jdbc:h2:mem:dddPermissions;MODE=MySQL"
})
@Import({
    DddPermissionApplicationService.class,
    JpaPermissionCatalogGateway.class,
    JpaPermissionUsageGateway.class,
    JpaApiRepositoryAdapter.class,
    JpaBusinessApplicationRepositoryAdapter.class,
    JpaPermissionRepositoryAdapter.class,
    JpaAuthorizationRuleRepositoryAdapter.class
})
class DddPermissionApplicationServiceTest extends PermissionUseCaseContract {
  @MockitoBean
  private RoleRepository roles;
  @MockitoBean
  private AuthorizationConstraints constraints;

  @Override
  protected void verifyChecks(int count) {
    if (count == 0) {
      verifyNoInteractions(roles, constraints);
    } else {
      verify(constraints, times(count)).requireValidRolePermissions(anyList(), anyList(), any());
    }
  }
}
