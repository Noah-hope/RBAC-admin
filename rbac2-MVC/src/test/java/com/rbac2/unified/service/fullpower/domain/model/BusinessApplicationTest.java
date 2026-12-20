package com.rbac2.unified.service.fullpower.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.rbac2.unified.service.fullpower.domain.collaboration.BusinessApplicationDependencies;
import com.rbac2.unified.service.fullpower.domain.gateway.PermissionCatalogGateway;
import com.rbac2.unified.service.fullpower.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

@DisplayName("FullPower 接入应用")
class BusinessApplicationTest {
  private final BusinessApplicationDependencies dependencies = mock(BusinessApplicationDependencies.class);
  private final BusinessApplicationRepository applications = mock(BusinessApplicationRepository.class);

  @Test
  @DisplayName("登记时拒绝已被停用应用占用的编码，冲突时不保存")
  void rejectDuplicateCode() {
    BusinessApplication existing = BusinessApplication.restore(1L, "course", "课程", ResourceStatus.DISABLED);
    when(dependencies.applications()).thenReturn(applications);
    when(applications.findByCode("course")).thenReturn(Optional.of(existing));
    BusinessApplication app = BusinessApplication.register("course", "新课程").attach(dependencies);

    assertThatThrownBy(app::save).isInstanceOfSatisfying(BusinessException.class,
        error -> assertThat(error.errorCode()).isEqualTo(ErrorCode.CONFLICT));
    verify(applications, never()).save(any());
  }

  @Test
  @DisplayName("已有应用改名和停用时不再查重，实际停用仍校验角色权限")
  void skipCodeCheckForExistingApplication() {
    BusinessApplication app = BusinessApplication.restore(1L, "course", "课程", ResourceStatus.ACTIVE)
        .attach(dependencies);
    PermissionCatalogGateway catalogs = mock(PermissionCatalogGateway.class);
    PermissionCatalog catalog = new PermissionCatalog(List.of(), Set.of());
    AuthorizationConstraints constraints = mock(AuthorizationConstraints.class);
    when(dependencies.applications()).thenReturn(applications);
    when(applications.save(app)).thenReturn(app);
    when(dependencies.permissionCatalogGateway()).thenReturn(catalogs);
    when(catalogs.loadAll()).thenReturn(catalog);
    when(dependencies.constraints()).thenReturn(constraints);
    when(dependencies.rules()).thenReturn(mock(AuthorizationRuleRepository.class));
    when(dependencies.roles()).thenReturn(mock(RoleRepository.class));

    assertThat(app.update("课程系统").getName()).isEqualTo("课程系统");
    assertThat(app.changeStatus(ResourceStatus.DISABLED).isActive()).isFalse();
    verify(applications, never()).findByCode(any());
    verify(applications, times(2)).save(app);
    verify(constraints).requireValidRolePermissions(List.of(), List.of(), catalog);
  }

  @ParameterizedTest
  @EnumSource(ResourceStatus.class)
  @DisplayName("重复启停直接返回当前应用，跳过保存和授权校验")
  void unchangedStatus(ResourceStatus status) {
    BusinessApplication app = BusinessApplication.restore(1L, "course", "课程", status).attach(dependencies);

    assertThat(app.changeStatus(status)).isSameAs(app);
    verifyNoInteractions(dependencies);
  }
}
