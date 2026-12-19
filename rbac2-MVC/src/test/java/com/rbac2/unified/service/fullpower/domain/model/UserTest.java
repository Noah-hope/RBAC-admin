package com.rbac2.unified.service.fullpower.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.rbac2.unified.service.fullpower.domain.collaboration.UserDependencies;
import com.rbac2.unified.service.fullpower.domain.repository.LoginSessionRepository;
import com.rbac2.unified.service.port.auth.TokenService;
import com.rbac2.unified.service.port.common.PasswordHasher;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import com.rbac2.unified.service.port.permission.PermissionType;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("FullPower 用户登录资格")
class UserTest {
  private final PasswordHasher hasher = mock(PasswordHasher.class);
  private final TokenService tokens = mock(TokenService.class);
  private final LoginSessionRepository sessions = mock(LoginSessionRepository.class);
  private final Instant expiry = Instant.parse("2030-01-01T00:00:00Z");
  private final User user = User.restore(1L, "alice", "甲", "123", "hash", 2L,
      ResourceStatus.ACTIVE, Set.of(3L))
      .attach(dependencies());
  private final BusinessApplication app = BusinessApplication.restore(4L, "course", "课程", ResourceStatus.ACTIVE);
  private final RoleHierarchy roles = new RoleHierarchy(List.of(
      Role.restore(3L, "教师", null, ResourceStatus.ACTIVE, Set.of(), Set.of(5L))));
  private final PermissionCatalog catalog = new PermissionCatalog(List.of(Permission.restore(
      5L, 4L, null, "登录", "application:login", PermissionType.BUTTON, ResourceStatus.ACTIVE)), Set.of(4L));

  private UserDependencies dependencies() {
    UserDependencies dependencies = mock(UserDependencies.class);
    when(dependencies.hasher()).thenReturn(hasher);
    when(dependencies.tokens()).thenReturn(tokens);
    when(dependencies.sessions()).thenReturn(sessions);
    return dependencies;
  }

  @Test
  @DisplayName("目标应用不存在时先校验密码，拒绝签发会话")
  void missingApplication() {
    when(hasher.matches("correct", "hash")).thenReturn(true);
    assertThatThrownBy(() -> user.login("wrong", null, roles, catalog, expiry))
        .isInstanceOfSatisfying(BusinessException.class, error ->
            assertThat(error.errorCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
    assertThatThrownBy(() -> user.login("correct", null, roles, catalog, expiry))
        .isInstanceOfSatisfying(BusinessException.class, error ->
            assertThat(error.errorCode()).isEqualTo(ErrorCode.FORBIDDEN));
    verifyNoInteractions(tokens, sessions);
  }

  @Test
  @DisplayName("账号停用时，密码错误返回未认证，密码正确返回禁止访问")
  void disabledAccount() {
    user.changeStatus(ResourceStatus.DISABLED);
    when(hasher.matches("correct", "hash")).thenReturn(true);
    reject("wrong", ErrorCode.UNAUTHENTICATED);
    reject("correct", ErrorCode.FORBIDDEN);
  }

  @Test
  @DisplayName("应用停用或失去登录权限时拒绝登录")
  void unavailableApplicationOrMissingPermission() {
    when(hasher.matches("correct", "hash")).thenReturn(true);
    BusinessApplication disabled = BusinessApplication.restore(4L, "course", "课程", ResourceStatus.DISABLED);
    assertThatThrownBy(() -> user.login("correct", disabled, roles, catalog, expiry))
        .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.FORBIDDEN));
    user.revokeRoles(Set.of(3L));
    reject("correct", ErrorCode.FORBIDDEN);
  }

  @Test
  @DisplayName("账号和应用启用且拥有登录权限时，仅为目标应用签发令牌")
  void loginWithPermission() {
    when(hasher.matches("correct", "hash")).thenReturn(true);
    when(tokens.issueToken(1L, "course", expiry)).thenReturn(new TokenService.IssuedToken("test", new byte[32]));
    LoginSession session = login("correct");
    assertThat(session.getUserId()).isEqualTo(1L);
    assertThat(session.getApplicationId()).isEqualTo(4L);
    verify(tokens).issueToken(1L, "course", expiry);
    verify(sessions).save(session);
  }

  private LoginSession login(String password) {
    return user.login(password, app, roles, catalog, expiry);
  }

  private void reject(String password, ErrorCode code) {
    assertThatThrownBy(() -> login(password)).isInstanceOfSatisfying(BusinessException.class,
        error -> assertThat(error.errorCode()).isEqualTo(code));
    verifyNoInteractions(tokens, sessions);
  }
}
