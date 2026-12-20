package com.rbac2.unified.service.fullpower.application.permission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaApiRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaAuthorizationRuleRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaBusinessApplicationRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaPermissionRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.gateway.fullpower.JpaPermissionCatalogGateway;
import com.rbac2.unified.infrastructure.persistence.gateway.shared.JpaPermissionUsageGateway;
import com.rbac2.unified.service.fullpower.domain.collaboration.PermissionDependencies;
import com.rbac2.unified.service.fullpower.domain.model.Api;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.fullpower.domain.repository.ApiRepository;
import com.rbac2.unified.service.fullpower.domain.repository.PermissionRepository;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.common.ResourceStatus;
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
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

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
  @MockitoSpyBean
  private PermissionRepository permissionRepository;
  @MockitoSpyBean
  private ApiRepository apis;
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

  @Test
  @DisplayName("全量替换接口并重复提交时，仅保存被解除关联的接口一次")
  void saveOnlyChangedApis(
      @Autowired
      PermissionUseCase permissions) {
    PermissionResult item = permissions.createPermission(1L, new ConfigurePermissionCommand(
        "编辑课程", "course:edit", PermissionType.BUTTON, null, List.of(1L, 2L)));
    clearInvocations(apis);
    ConfigurePermissionCommand command = new ConfigurePermissionCommand(
        "编辑课程", "course:edit", PermissionType.BUTTON, null, List.of(2L));

    permissions.updatePermission(1L, item.id(), command);
    permissions.updatePermission(1L, item.id(), command);

    assertThat(permissions.getPermission(1L, item.id()).apiIds()).containsExactly(2L);
    ArgumentCaptor<Api> changed = ArgumentCaptor.forClass(Api.class);
    verify(apis).save(changed.capture());
    assertThat(changed.getValue().getId()).isEqualTo(1L);
  }

  @Test
  @DisplayName("重复启停权限时仅在状态变化时保存和校验，重复请求仍返回关联接口")
  void changeStatusOnlyOncePerTransition(
      @Autowired
      PermissionUseCase permissions) {
    PermissionResult item = permissions.createPermission(1L, new ConfigurePermissionCommand(
        "编辑课程", "course:edit", PermissionType.BUTTON, null, List.of(2L)));
    clearInvocations(permissionRepository);

    for (ResourceStatus status : List.of(ResourceStatus.DISABLED, ResourceStatus.ACTIVE)) {
      PermissionResult changed = permissions.changePermissionStatus(1L, item.id(), status);
      assertThat(changed.status()).isEqualTo(status);
      assertThat(changed.apiIds()).containsExactly(2L);
      assertThat(permissions.changePermissionStatus(1L, item.id(), status)).isEqualTo(changed);
    }
    verify(permissionRepository, times(2)).save(any());
    verifyChecks(2);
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
