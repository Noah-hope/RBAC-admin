package com.rbac2.unified.service.ddd.application.permission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaApiRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaAuthorizationRuleRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaBusinessApplicationRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaPermissionRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.gateway.ddd.JpaPermissionCatalogGateway;
import com.rbac2.unified.infrastructure.persistence.gateway.shared.JpaPermissionUsageGateway;
import com.rbac2.unified.service.ddd.domain.model.Api;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.repository.ApiRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.common.ResourceStatus;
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
  @Autowired
  private PermissionUseCase service;
  @MockitoSpyBean
  private PermissionRepository permissions;
  @MockitoSpyBean
  private ApiRepository apis;
  @MockitoBean
  private RoleRepository roles;
  @MockitoBean
  private AuthorizationConstraints constraints;

  @Test
  @DisplayName("解除部分接口关联并重复提交时，仅保存被解除关联的接口一次")
  void saveOnlyChangedApis() {
    PermissionResult item = service.createPermission(1L, new ConfigurePermissionCommand(
        "编辑课程", "course:edit", PermissionType.BUTTON, null, List.of(1L, 2L)));
    clearInvocations(apis);
    ConfigurePermissionCommand command = new ConfigurePermissionCommand(
        "编辑课程", "course:edit", PermissionType.BUTTON, null, List.of(2L));

    service.updatePermission(1L, item.id(), command);
    service.updatePermission(1L, item.id(), command);

    assertThat(service.getPermission(1L, item.id()).apiIds()).containsExactly(2L);
    ArgumentCaptor<Api> changed = ArgumentCaptor.forClass(Api.class);
    verify(apis).save(changed.capture());
    assertThat(changed.getValue().getId()).isEqualTo(1L);
  }

  @Test
  @DisplayName("连续停用同一权限仅保存和校验一次，重复请求仍返回关联接口")
  void disablePermissionTwice() {
    PermissionResult item = service.createPermission(1L, new ConfigurePermissionCommand(
        "编辑课程", "course:edit", PermissionType.BUTTON, null, List.of(2L)));
    clearInvocations(permissions);

    PermissionResult disabled = service.changePermissionStatus(1L, item.id(), ResourceStatus.DISABLED);
    assertThat(disabled.status()).isEqualTo(ResourceStatus.DISABLED);
    assertThat(disabled.apiIds()).containsExactly(2L);
    assertThat(service.changePermissionStatus(1L, item.id(), ResourceStatus.DISABLED)).isEqualTo(disabled);
    verify(permissions).save(any());
    verifyChecks(1);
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
