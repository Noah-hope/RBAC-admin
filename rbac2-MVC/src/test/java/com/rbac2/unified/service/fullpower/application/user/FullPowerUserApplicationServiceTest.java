package com.rbac2.unified.service.fullpower.application.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rbac2.unified.infrastructure.config.FullPowerConstraintConfiguration;
import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaApiRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaAuthorizationRuleRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaBusinessApplicationRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaDepartmentRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaLoginSessionRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaPermissionRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaRoleRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaUserRepositoryAdapter;
import com.rbac2.unified.infrastructure.security.BCryptPasswordHasher;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.fullpower.application.auth.FullPowerPermissionCheckApplicationService;
import com.rbac2.unified.service.fullpower.application.auth.PermissionCheckCatalogService;
import com.rbac2.unified.service.fullpower.domain.collaboration.UserDependencies;
import com.rbac2.unified.service.fullpower.domain.model.User;
import com.rbac2.unified.service.fullpower.domain.repository.UserRepository;
import com.rbac2.unified.service.port.auth.TokenService;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import com.rbac2.unified.service.port.user.UserUseCaseContract;
import com.rbac2.unified.service.port.user.command.CreateUserCommand;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** 使用 FullPower 领域仓储验证用户用例。 */
@TestPropertySource(properties = {
    "app.backend-strategy=fullpower",
    "spring.datasource.url=jdbc:h2:mem:fullpowerUsers;MODE=MySQL"
})
@Import({
    FullPowerUserApplicationService.class,
    UserCatalogService.class,
    UserDependencies.class,
    JpaApiRepositoryAdapter.class,
    JpaBusinessApplicationRepositoryAdapter.class,
    JpaPermissionRepositoryAdapter.class,
    JpaAuthorizationRuleRepositoryAdapter.class,
    JpaDepartmentRepositoryAdapter.class,
    JpaUserRepositoryAdapter.class,
    JpaRoleRepositoryAdapter.class,
    JpaLoginSessionRepositoryAdapter.class,
    BCryptPasswordHasher.class,
    ProtectedData.class,
    FullPowerConstraintConfiguration.class,
    PermissionCheckCatalogService.class,
    FullPowerPermissionCheckApplicationService.class
})
class FullPowerUserApplicationServiceTest extends UserUseCaseContract {
  @MockitoBean
  private TokenService tokens;

  @Autowired
  private UserCatalogService catalog;
  @Autowired
  private UserRepository users;

  @Test
  @DisplayName("用户目录在下级部门创建并保存默认启用、未分配角色的账号")
  void createUser() {
    User created = catalog.createUser(new CreateUserCommand("alice", "学生", "123", 3L, "test-pass"));

    assertThat(created.getId()).isNotNull();
    assertThat(created.getDepartmentId()).isEqualTo(3L);
    assertThat(created.getStatus()).isEqualTo(ResourceStatus.ACTIVE);
    assertThat(created.getRoleIds()).isEmpty();
    assertThat(users.findByUsername("alice")).get().extracting(User::getId).isEqualTo(created.getId());
  }

  @Test
  @DisplayName("越界和不存在的部门分别拒绝创建，均不写入账号")
  void rejectInvalidDepartment() {
    rejectCreation(4L, ErrorCode.FORBIDDEN);
    rejectCreation(99L, ErrorCode.NOT_FOUND);
  }

  private void rejectCreation(Long departmentId, ErrorCode code) {
    CreateUserCommand command = new CreateUserCommand("alice", "学生", "123", departmentId, "test-pass");
    assertThatThrownBy(() -> catalog.createUser(command))
        .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.errorCode()).isEqualTo(code));
    assertThat(users.findByUsername(command.username())).isEmpty();
  }
}
