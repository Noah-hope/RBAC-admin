package com.rbac2.unified.service.fullpower.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.rbac2.unified.service.fullpower.domain.collaboration.ApplicationDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.DepartmentDependencies;
import com.rbac2.unified.service.fullpower.domain.collaboration.RoleDependencies;
import com.rbac2.unified.service.fullpower.domain.repository.ApplicationRepository;
import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 验证从仓储恢复的数据在装配前后保留业务状态，且拒绝的变更不写审计。 */
class FullPowerEntityTest {
  private final SessionUser admin = new SessionUser(1L, "admin", "总管理员", null, "TOTAL_ADMIN");

  @Test
  @DisplayName("FullPower 角色在装配后仍保留恢复时的直接权限和继承关系")
  void attachedRoleKeepsSnapshot() {
    Set<Long> permissions = new HashSet<>(Set.of(17L));
    Role role = Role.restore(3L, RoleType.BUSINESS, "教师", "教学管理", ResourceStatus.ACTIVE,
        permissions, Set.of(2L), null);
    permissions.clear();

    RoleDependencies dependencies = new RoleDependencies(mock(), mock(), mock(), mock());
    assertThat(role.attach(dependencies)).isSameAs(role);
    assertThat(role.directPermissionIds()).containsExactly(17L);
    assertThat(role.parentRoleIds()).containsExactly(2L);
    assertThatThrownBy(() -> role.parentRoleIds().clear()).isInstanceOf(UnsupportedOperationException.class);
    verifyNoInteractions(dependencies.roles(), dependencies.constraints(), dependencies.audit());
  }

  @Test
  @DisplayName("FullPower 部门移动到下级时在保存和审计前拒绝")
  void descendantCannotBecomeParent() {
    DepartmentRepository departments = mock();
    OperationLogWriter audit = mock();
    Department root = Department.restore(1L, "院系", null, null);
    Department child = Department.restore(2L, "教研室", 1L, null);
    when(departments.find(1L)).thenReturn(Optional.of(root));
    when(departments.find(2L)).thenReturn(Optional.of(child));
    root.attach(new DepartmentDependencies(departments, new DepartmentTree(departments), audit));

    assertThatThrownBy(() -> root.update(admin, null, true, 2L))
        .isInstanceOf(ManagementFailure.class)
        .extracting("reason").isEqualTo(ManagementFailure.Reason.INVALID_REQUEST);
    assertThat(root.parentId()).isNull();
    verifyNoInteractions(audit);
  }

  @Test
  @DisplayName("FullPower 编辑权限资料保留接口关联，明确提交空列表才清除")
  void revisionDistinguishesMissingAndEmptyRoutes() {
    ApplicationRepository applications = mock();
    PermissionDefinition permission = PermissionDefinition.restore(9L, 3L, null, "课程", "course:view",
        PermissionType.MENU, ResourceStatus.ACTIVE, Set.of(21L), null);
    permission.attach(new ApplicationDependencies(applications, mock(), mock()));

    PermissionDefinition renamed = permission.revise("课程列表", "course:view", ResourceStatus.ACTIVE, null);
    PermissionDefinition cleared = renamed.revise("课程列表", "course:view", ResourceStatus.ACTIVE, List.of());
    assertThat(renamed.apiIds()).containsExactly(21L);
    assertThat(cleared.apiIds()).isEmpty();
    assertThat(cleared.applicationId()).isEqualTo(3L);
    verifyNoInteractions(applications);
  }
}
