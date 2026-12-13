package com.rbac2.unified.service.fullpower.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.rbac2.unified.service.fullpower.domain.collaboration.UserDependencies;
import com.rbac2.unified.service.fullpower.domain.gateway.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.domain.gateway.LoginApplicationGateway;
import com.rbac2.unified.service.fullpower.domain.gateway.LoginIdentityGateway;
import com.rbac2.unified.service.fullpower.domain.gateway.PendingPermissionRequests;
import com.rbac2.unified.service.fullpower.domain.model.User.AccessToken;
import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.fullpower.domain.repository.ManagedUserRepository;
import com.rbac2.unified.service.fullpower.domain.repository.UserRoleRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.auth.gateway.LoginAttemptGuard;
import com.rbac2.unified.service.port.auth.gateway.PasswordHasher;
import com.rbac2.unified.service.shared.AuthenticationFailure;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 不启动 Spring 的 FullPower User 领域对象单元测试。 */
class FullPowerUserDomainTest {

  @Test
  @DisplayName("FullPower User 登录：限流、密码校验、准入判定、旧密码升级和令牌签发均在领域对象内完成")
  void loginUpgradesLegacyPasswordAndIssuesToken() {
    ManagedUserRepository users = mock(ManagedUserRepository.class);
    LoginIdentityGateway identity = mock(LoginIdentityGateway.class);
    LoginAttemptGuard attempts = mock(LoginAttemptGuard.class);
    LoginApplicationGateway applications = mock(LoginApplicationGateway.class);

    when(identity.matches("secret", "$argon2$old")).thenReturn(true);
    when(applications.findByCode("app-a"))
        .thenReturn(Optional.of(new ApplicationAdmission.Application(10L, true)));
    when(applications.allowedApplicationIds(List.of(2L))).thenReturn(Set.of(10L));
    when(identity.upgradedDigest("secret", "$argon2$old")).thenReturn(Optional.of("$bcrypt$new"));
    when(identity.openSession(eq(7L), eq(List.of("app-a")), any(Instant.class))).thenReturn("jwt-token");

    UserDependencies dependencies = new UserDependencies(
        users,
        mock(UserRoleRepository.class),
        identity,
        attempts,
        new ApplicationAdmission(applications),
        new DepartmentTree(mock(DepartmentRepository.class)),
        mock(PasswordHasher.class),
        mock(AuthorizationChanges.class),
        new PermissionSettlement(mock(PendingPermissionRequests.class)),
        mock(OperationLogWriter.class));

    User user = User.restore(
        7L, "alice", "爱丽丝", "13800000000", 3L, "$argon2$old", UserStatus.ACTIVE, Set.of(2L), null);
    when(users.findByUsername("alice")).thenReturn(Optional.of(user));

    AccessToken token = User.login("alice", "secret", List.of("app-a"), "127.0.0.1", dependencies);

    assertThat(token.value()).isEqualTo("jwt-token");
    assertThat(user.getPasswordHash()).isEqualTo("$bcrypt$new");
    verify(attempts).requireAvailable("127.0.0.1");
    verify(users).upgradePassword(7L, "$bcrypt$new");
    verify(attempts).recordSuccess("127.0.0.1");
  }

  @Test
  @DisplayName("FullPower User 登录：停用账号拒绝登录且不计入密码错误次数")
  void disabledUserCannotLogin() {
    ManagedUserRepository users = mock(ManagedUserRepository.class);
    LoginIdentityGateway identity = mock(LoginIdentityGateway.class);
    LoginAttemptGuard attempts = mock(LoginAttemptGuard.class);
    when(identity.matches("secret", "$hash")).thenReturn(true);

    UserDependencies dependencies = new UserDependencies(
        users,
        mock(UserRoleRepository.class),
        identity,
        attempts,
        new ApplicationAdmission(mock(LoginApplicationGateway.class)),
        new DepartmentTree(mock(DepartmentRepository.class)),
        mock(PasswordHasher.class),
        mock(AuthorizationChanges.class),
        new PermissionSettlement(mock(PendingPermissionRequests.class)),
        mock(OperationLogWriter.class));

    User user = User.restore(
        8L, "bob", "鲍勃", null, 3L, "$hash", UserStatus.DISABLED, Set.of(2L), null);
    when(users.findByUsername("bob")).thenReturn(Optional.of(user));

    assertThatThrownBy(() -> User.login("bob", "secret", List.of("app-a"), "127.0.0.1", dependencies))
        .isInstanceOf(AuthenticationFailure.class)
        .extracting("reason")
        .isEqualTo(AuthenticationFailure.Reason.ACCOUNT_DISABLED);
    verify(attempts, never()).recordFailure("127.0.0.1");
  }

  @Test
  @DisplayName("FullPower User 替换业务角色：保留预置部门管理员角色并同步结算与审计")
  void replaceBusinessRolesPreservesPresetAdminRole() {
    UserRoleRepository assignments = mock(UserRoleRepository.class);
    AuthorizationChanges constraints = mock(AuthorizationChanges.class);
    PendingPermissionRequests pending = mock(PendingPermissionRequests.class);
    OperationLogWriter audit = mock(OperationLogWriter.class);
    DepartmentRepository departmentRepository = mock(DepartmentRepository.class);
    when(departmentRepository.findAll()).thenReturn(List.of(Department.restore(1L, "研发部", null, null)));

    when(assignments.findRoles(Set.of(20L)))
        .thenReturn(List.of(new User.AssignedRole(20L, "测试员", true)));
    when(assignments.findRoles(Set.of(1L, 10L)))
        .thenReturn(List.of(
            new User.AssignedRole(1L, "部门管理员", false),
            new User.AssignedRole(10L, "开发员", true)));
    when(pending.findPending(List.of(9L))).thenReturn(List.of());

    UserDependencies dependencies = new UserDependencies(
        mock(ManagedUserRepository.class),
        assignments,
        mock(LoginIdentityGateway.class),
        mock(LoginAttemptGuard.class),
        new ApplicationAdmission(mock(LoginApplicationGateway.class)),
        new DepartmentTree(departmentRepository),
        mock(PasswordHasher.class),
        constraints,
        new PermissionSettlement(pending),
        audit);

    User user = User.restore(
        9L, "charlie", "查理", null, 1L, "$hash", UserStatus.ACTIVE, Set.of(1L, 10L), dependencies);
    SessionUser totalAdmin = new SessionUser(100L, "admin", "总管理员", null, "TOTAL_ADMIN");

    user.replaceBusinessRoles(totalAdmin, Set.of(20L));

    assertThat(user.getRoleIds()).containsExactlyInAnyOrder(1L, 20L);
    verify(assignments).replace(9L, new RoleAssignmentChange(Set.of(20L), Set.of(10L)));
    verify(constraints).validateAssignments(null);
    verify(audit).recordUserScope(eq(totalAdmin), eq("修改用户授权"), any(), anyList());
  }

  @Test
  @DisplayName("FullPower User 登录：账号不存在时由领域记录失败并拒绝，且先执行限流检查")
  void loginEnforcesRateLimitAndRecordsMissingUserFailure() {
    ManagedUserRepository users = mock(ManagedUserRepository.class);
    LoginAttemptGuard attempts = mock(LoginAttemptGuard.class);
    when(users.findByUsername("nobody")).thenReturn(Optional.empty());

    UserDependencies dependencies = new UserDependencies(
        users,
        mock(UserRoleRepository.class),
        mock(LoginIdentityGateway.class),
        attempts,
        new ApplicationAdmission(mock(LoginApplicationGateway.class)),
        new DepartmentTree(mock(DepartmentRepository.class)),
        mock(PasswordHasher.class),
        mock(AuthorizationChanges.class),
        new PermissionSettlement(mock(PendingPermissionRequests.class)),
        mock(OperationLogWriter.class));

    assertThatThrownBy(() -> User.login("nobody", "secret", List.of("app-a"), "10.0.0.1", dependencies))
        .isInstanceOf(AuthenticationFailure.class)
        .extracting("reason")
        .isEqualTo(AuthenticationFailure.Reason.UNAUTHENTICATED);

    verify(attempts).requireAvailable("10.0.0.1");
    verify(attempts).recordFailure("10.0.0.1");
  }

  @Test
  @DisplayName("FullPower User 可见性校验：非管理员查看用户由领域对象直接拒绝")
  void nonAdministratorCannotReadUser() {
    UserDependencies dependencies = new UserDependencies(
        mock(ManagedUserRepository.class),
        mock(UserRoleRepository.class),
        mock(LoginIdentityGateway.class),
        mock(LoginAttemptGuard.class),
        new ApplicationAdmission(mock(LoginApplicationGateway.class)),
        new DepartmentTree(mock(DepartmentRepository.class)),
        mock(PasswordHasher.class),
        mock(AuthorizationChanges.class),
        new PermissionSettlement(mock(PendingPermissionRequests.class)),
        mock(OperationLogWriter.class));

    User user = User.restore(
        11L, "dave", "戴夫", null, 1L, "$hash", UserStatus.ACTIVE, Set.of(), dependencies);
    SessionUser normalUser = new SessionUser(200L, "user", "普通用户", 1L, "NONE");

    assertThatThrownBy(() -> user.requireReadableBy(normalUser))
        .isInstanceOf(ManagementFailure.class)
        .extracting("reason")
        .isEqualTo(ManagementFailure.Reason.FORBIDDEN);
  }
}
