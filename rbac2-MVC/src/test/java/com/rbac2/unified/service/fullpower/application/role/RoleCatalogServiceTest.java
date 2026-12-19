package com.rbac2.unified.service.fullpower.application.role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.rbac2.unified.service.fullpower.domain.collaboration.RoleDependencies;
import com.rbac2.unified.service.fullpower.domain.model.Role;
import com.rbac2.unified.service.fullpower.domain.repository.ApiRepository;
import com.rbac2.unified.service.fullpower.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.fullpower.domain.repository.PermissionRepository;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import com.rbac2.unified.service.port.role.RoleUsageGateway;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("FullPower 角色目录")
class RoleCatalogServiceTest {

  @Test
  @DisplayName("目录按 ID 加载并装配角色，由角色检查引用后删除自身")
  void loadRole() {
    RoleRepository roles = mock(RoleRepository.class);
    RoleDependencies dependencies = mock(RoleDependencies.class);
    when(dependencies.roles()).thenReturn(roles);
    RoleUsageGateway usage = mock(RoleUsageGateway.class);
    when(dependencies.usageGateway()).thenReturn(usage);
    RoleCatalogService catalog = new RoleCatalogService(dependencies, mock(ApiRepository.class),
        mock(BusinessApplicationRepository.class), mock(PermissionRepository.class));
    Role role = Role.restore(5L, "教师", null, ResourceStatus.ACTIVE, Set.of(), Set.of());
    when(roles.findById(5L)).thenReturn(Optional.of(role));

    catalog.load(5L).delete();

    verify(roles).findById(5L);
    verify(usage).hasUsers(5L);
    verify(roles).hasChildren(5L);
    verify(usage).isReferencedByRule(5L);
    verify(roles).delete(role);
    assertThatThrownBy(() -> catalog.load(6L))
        .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.NOT_FOUND));
  }
}
