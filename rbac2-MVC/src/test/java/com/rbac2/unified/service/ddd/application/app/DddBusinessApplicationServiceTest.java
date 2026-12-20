package com.rbac2.unified.service.ddd.application.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.rbac2.unified.service.ddd.domain.gateway.PermissionCatalogGateway;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.model.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.LoginSessionRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.app.ApplicationUsageGateway;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("DDD 接入应用服务")
class DddBusinessApplicationServiceTest {
  @ParameterizedTest
  @CsvSource({"ACTIVE, DISABLED", "DISABLED, ACTIVE"})
  @DisplayName("连续两次启用或停用应用，仅首次保存、加载权限目录并校验角色权限")
  void changeApplicationStatus(ResourceStatus initial, ResourceStatus target) {
    BusinessApplicationRepository applications = mock(BusinessApplicationRepository.class);
    AuthorizationRuleRepository rules = mock(AuthorizationRuleRepository.class);
    RoleRepository roles = mock(RoleRepository.class);
    AuthorizationConstraints constraints = mock(AuthorizationConstraints.class);
    PermissionCatalogGateway catalogs = mock(PermissionCatalogGateway.class);
    DddBusinessApplicationService service = new DddBusinessApplicationService(applications,
        mock(LoginSessionRepository.class), rules, roles, constraints, mock(ApplicationUsageGateway.class), catalogs);
    BusinessApplication app = BusinessApplication.restore(5L, "course", "课程", initial);
    PermissionCatalog catalog = new PermissionCatalog(List.of(), Set.of());
    when(applications.findById(5L)).thenReturn(Optional.of(app));
    when(applications.save(app)).thenReturn(app);
    when(catalogs.loadAll()).thenReturn(catalog);

    ApplicationResult changed = service.changeApplicationStatus(5L, target);
    assertThat(changed).isEqualTo(new ApplicationResult(5L, target, "课程", "course"));
    assertThat(service.changeApplicationStatus(5L, target)).isEqualTo(changed);

    verify(applications).save(app);
    verify(catalogs).loadAll();
    verify(rules).findAll();
    verify(roles).findAll();
    verify(constraints).requireValidRolePermissions(List.of(), List.of(), catalog);
  }
}
