package com.rbac2.unified.service.fullpower.application.permission;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaApiRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaAuthorizationRuleRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaBusinessApplicationRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaPermissionRepositoryAdapter;
import com.rbac2.unified.service.fullpower.domain.collaboration.PermissionDependencies;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.permission.PermissionUseCaseContract;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** 使用 FullPower 领域仓储验证权限用例。 */
@TestPropertySource(properties = {
    "app.backend-strategy=fullpower",
    "spring.datasource.url=jdbc:h2:mem:fullpowerPermissions;MODE=MySQL"
})
@Import({
    FullPowerPermissionApplicationService.class,
    PermissionCatalogService.class,
    PermissionDependencies.class,
    JpaApiRepositoryAdapter.class,
    JpaBusinessApplicationRepositoryAdapter.class,
    JpaPermissionRepositoryAdapter.class,
    JpaAuthorizationRuleRepositoryAdapter.class
})
class FullPowerPermissionApplicationServiceTest extends PermissionUseCaseContract {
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
