package com.rbac2.unified.service.fullpower.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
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

  /** 模拟仓储每次返回未装配的新对象，登记并改名后仍可读取权限树。 */
  @Test
  @DisplayName("FullPower 应用登记和更新结果均可继续调用领域方法")
  void savedApplicationKeepsDependencies() {
    ApplicationRepository applications = mock();
    ApplicationDependencies dependencies = new ApplicationDependencies(applications, mock(), mock());
    when(applications.save(any())).thenReturn(
        BusinessApplication.restore(3L, "course", "课程", false, ResourceStatus.ACTIVE, null),
        BusinessApplication.restore(3L, "course", "教学", false, ResourceStatus.ACTIVE, null));
    when(applications.savePermission(any())).thenReturn(PermissionDefinition.restore(
        9L, 3L, null, "登录应用", "application:login", PermissionType.LOGIN, ResourceStatus.ACTIVE, Set.of(), null));

    BusinessApplication saved = BusinessApplication.create("课程", "course", dependencies).register(admin);
    BusinessApplication updated = saved.update(admin, "教学", null);

    assertThat(updated.tree().app().name()).isEqualTo("教学");
    verify(applications).permissions(3L);
  }

  /** 用更新结果再次替换接口，验证两次保存都恢复了仓储依赖。 */
  @Test
  @DisplayName("FullPower 权限登记和更新结果均可继续修改接口关联")
  void savedPermissionKeepsDependencies() {
    ApplicationRepository applications = mock();
    ApplicationDependencies dependencies = new ApplicationDependencies(applications, mock(), mock());
    when(applications.savePermission(any())).thenAnswer(invocation -> {
      PermissionDefinition state = invocation.getArgument(0);
      return PermissionDefinition.restore(9L, 3L, null, state.name(), state.code(), state.type(),
          state.status(), state.apiIds(), null);
    });
    when(applications.containsRoutes(3L, List.of(21L))).thenReturn(true);

    PermissionDefinition saved = PermissionDefinition.create(3L, "课程", "course:view",
        PermissionType.MENU, null, List.of(), dependencies).register();
    PermissionDefinition updated = saved.revise("教学", saved.code(), saved.status(), null).update(false);
    updated.revise(updated.name(), updated.code(), updated.status(), List.of(21L)).update(true);

    verify(applications).replaceRoutes(9L, List.of(21L));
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
