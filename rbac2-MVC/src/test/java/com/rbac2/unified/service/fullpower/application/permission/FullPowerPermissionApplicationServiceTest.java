package com.rbac2.unified.service.fullpower.application.permission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaApiRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaAuthorizationRuleRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaBusinessApplicationRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaPermissionRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.gateway.fullpower.JpaPermissionCatalogGateway;
import com.rbac2.unified.infrastructure.persistence.gateway.fullpower.JpaPermissionUsageGateway;
import com.rbac2.unified.service.fullpower.domain.collaboration.PermissionDependencies;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import com.rbac2.unified.service.port.permission.PermissionType;
import com.rbac2.unified.service.port.permission.PermissionUseCase;
import com.rbac2.unified.service.port.permission.PermissionUseCaseContract;
import com.rbac2.unified.service.port.permission.command.ConfigurePermissionCommand;
import com.rbac2.unified.service.port.permission.result.PermissionResult;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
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
    JpaPermissionCatalogGateway.class,
    JpaPermissionUsageGateway.class,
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

  @Test
  @DisplayName("新增登录权限先定位指定菜单，再校验登录权限的最终类型和归属")
  void resolveMenuBeforeValidatingLoginType(
      @Autowired
      PermissionUseCase permissions) {
    ConfigurePermissionCommand command = new ConfigurePermissionCommand(
        "登录", "application:login", PermissionType.MENU, 999L, List.of());
    assertThatThrownBy(() -> permissions.createPermission(1L, command))
        .isInstanceOfSatisfying(BusinessException.class,
            error -> assertThat(error.errorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    assertThat(permissions.listPermissions(1L)).isEmpty();
  }

  @Test
  @DisplayName("不同应用允许使用相同权限标识，编辑本权限可保留原标识")
  void reuseCodeAcrossApplications(
      @Autowired
      PermissionUseCase permissions) {
    ConfigurePermissionCommand create = new ConfigurePermissionCommand(
        "查看", "course:view", PermissionType.MENU, null, List.of());
    PermissionResult first = permissions.createPermission(1L, create);
    PermissionResult second = permissions.createPermission(2L, create);
    PermissionResult renamed = permissions.updatePermission(1L, first.id(),
        new ConfigurePermissionCommand("查看课程", create.code(), create.type(), null, List.of()));

    assertThat(renamed.id()).isEqualTo(first.id());
    assertThat(renamed.name()).isEqualTo("查看课程");
    assertThat(permissions.getPermission(2L, second.id())).isEqualTo(second);
    verifyChecks(0);
  }

  @Override
  protected void verifyChecks(int count) {
    if (count == 0) {
      verifyNoInteractions(roles, constraints);
    } else {
      verify(constraints, times(count)).requireValidRolePermissions(anyList(), anyList(), any());
    }
  }
}
