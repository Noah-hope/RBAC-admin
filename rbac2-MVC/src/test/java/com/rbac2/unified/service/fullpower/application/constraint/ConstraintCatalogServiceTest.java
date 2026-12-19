package com.rbac2.unified.service.fullpower.application.constraint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.rbac2.unified.service.fullpower.domain.collaboration.AuthorizationRuleDependencies;
import com.rbac2.unified.service.fullpower.domain.gateway.PermissionCatalogGateway;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule;
import com.rbac2.unified.service.fullpower.domain.model.CardinalityPolicy;
import com.rbac2.unified.service.fullpower.domain.model.Department;
import com.rbac2.unified.service.fullpower.domain.model.Role;
import com.rbac2.unified.service.fullpower.domain.model.User;
import com.rbac2.unified.service.fullpower.domain.repository.AuthorizationRuleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.fullpower.domain.repository.UserRepository;
import com.rbac2.unified.service.port.common.CurrentIdentity;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Holder;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Usage;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("FullPower 基数规则占用明细")
class ConstraintCatalogServiceTest {
  private final RoleRepository roles = mock(RoleRepository.class);
  private final UserRepository users = mock(UserRepository.class);
  private final DepartmentRepository departments = mock(DepartmentRepository.class);
  private final AuthorizationRuleDependencies dependencies = new AuthorizationRuleDependencies(
      mock(AuthorizationRuleRepository.class), roles, users, mock(PermissionCatalogGateway.class),
      new AuthorizationConstraints(List.of(new CardinalityPolicy())));
  private final ConstraintCatalogService catalog = new ConstraintCatalogService(
      dependencies, () -> new CurrentIdentity(1L, "rbac-admin"), departments, List.of(new RuleMapping.CardinalityMapping()));

  @Test
  @DisplayName("角色持有人全局去重，明细只包含管理范围内的有效持有人")
  void showVisibleUsersOnly() {
    when(departments.findAll()).thenReturn(List.of(
        Department.restore(1L, "学校", null), Department.restore(2L, "学院", 1L), Department.restore(3L, "系", 2L)));
    when(roles.findAll()).thenReturn(List.of(
        Role.restore(8L, "教师", null, ResourceStatus.ACTIVE, Set.of(), Set.of()),
        Role.restore(9L, "导师", null, ResourceStatus.ACTIVE, Set.of(8L), Set.of())));
    User manager = User.restore(1L, "manager", "管理员", "123", "hash", 2L, ResourceStatus.ACTIVE, Set.of());
    when(users.findById(1L)).thenReturn(Optional.of(manager));
    when(users.findAll()).thenReturn(List.of(manager,
        User.restore(2L, "alice", "甲", "123", "hash", 3L, ResourceStatus.ACTIVE, Set.of(8L, 9L)),
        User.restore(3L, "bob", "乙", "123", "hash", 1L, ResourceStatus.ACTIVE, Set.of(9L)),
        User.restore(4L, "carol", "丙", "123", "hash", 2L, ResourceStatus.DISABLED, Set.of(8L))));

    AuthorizationRule rule = AuthorizationRule.cardinality("教师人数", TargetType.UR, 8L, 2);
    assertThat(catalog.toResult(rule).usage()).isEqualTo(new Usage(2, List.of(new Holder(2L, "甲"))));
  }

  @Test
  @DisplayName("权限占用只展示直接获授的角色，包含停用角色")
  void showDirectRolesOnly() {
    when(roles.findAll()).thenReturn(List.of(
        Role.restore(8L, "教师", null, ResourceStatus.ACTIVE, Set.of(), Set.of(5L)),
        Role.restore(9L, "导师", null, ResourceStatus.ACTIVE, Set.of(8L), Set.of()),
        Role.restore(10L, "助教", null, ResourceStatus.DISABLED, Set.of(), Set.of(5L))));

    AuthorizationRule rule = AuthorizationRule.cardinality("课程权限", TargetType.RP, 5L, 2);
    assertThat(catalog.toResult(rule).usage()).isEqualTo(
        new Usage(2, List.of(new Holder(8L, "教师"), new Holder(10L, "助教"))));
    verifyNoInteractions(users, departments);
  }
}
