package com.rbac2.unified.service.ddd.application.role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.rbac2.unified.service.ddd.domain.gateway.PermissionCatalogGateway;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.repository.ApiRepository;
import com.rbac2.unified.service.ddd.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.ddd.domain.repository.UserRepository;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.role.RoleUsageGateway;
import com.rbac2.unified.service.port.role.result.RoleResult;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("DDD 角色应用服务")
class DddRoleApplicationServiceTest {
  @Test
  @DisplayName("连续停用同一角色，仅首次加载权限目录、保存角色并校验授权约束")
  void changeRoleStatus() {
    RoleRepository roles = mock(RoleRepository.class);
    AuthorizationRuleRepository rules = mock(AuthorizationRuleRepository.class);
    AuthorizationConstraints constraints = mock(AuthorizationConstraints.class);
    PermissionCatalogGateway catalogs = mock(PermissionCatalogGateway.class);
    DddRoleApplicationService service = new DddRoleApplicationService(roles, rules, mock(UserRepository.class),
        mock(BusinessApplicationRepository.class), mock(PermissionRepository.class), mock(ApiRepository.class),
        constraints, mock(RoleUsageGateway.class), catalogs);
    Role role = Role.restore(5L, "教师", null, ResourceStatus.ACTIVE, Set.of(), Set.of());
    PermissionCatalog catalog = new PermissionCatalog(List.of(), Set.of());
    when(roles.findById(5L)).thenReturn(Optional.of(role));
    when(roles.save(role)).thenReturn(role);
    when(roles.findAll()).thenReturn(List.of(role));
    when(catalogs.loadAll()).thenReturn(catalog);

    RoleResult disabled = service.changeRoleStatus(5L, ResourceStatus.DISABLED);
    assertThat(disabled.status()).isEqualTo(ResourceStatus.DISABLED);
    assertThat(service.changeRoleStatus(5L, ResourceStatus.DISABLED)).isEqualTo(disabled);

    verify(catalogs).loadAll();
    verify(roles).save(role);
    verify(rules).findAll();
    verify(constraints).requireValid(List.of(), List.of(), List.of(role), catalog);
  }
}
