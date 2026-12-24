package com.rbac2.unified;

import static com.rbac2.unified.service.port.common.ResourceStatus.ACTIVE;
import static com.rbac2.unified.service.port.common.ResourceStatus.DISABLED;
import static com.rbac2.unified.service.port.permission.PermissionType.BUTTON;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.rbac2.unified.service.ddd.domain.model.Api;
import com.rbac2.unified.service.ddd.domain.model.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.model.LoginSession;
import com.rbac2.unified.service.ddd.domain.model.Permission;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.port.auth.TokenService;
import com.rbac2.unified.service.port.common.PasswordHasher;
import com.rbac2.unified.service.port.common.RequestMethod;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 使用真实用户、应用和角色校验登录资格，只替换密码比对与令牌签发。 */
@DisplayName("登录资格、应用隔离与原会话")
class LoginBusinessTest {
  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
  private static final Instant EXPIRY = NOW.plusSeconds(3600);
  private final PasswordHasher passwords = mock(PasswordHasher.class);
  private final TokenService tokens = mock(TokenService.class);
  private final BusinessApplication app = BusinessApplication.restore(1L, "course", "课程", ACTIVE);
  private final Permission login = Permission.restore(10L, 1L, null, "登录", Permission.LOGIN_CODE, BUTTON, ACTIVE);
  private final Permission other = Permission.restore(20L, 2L, null, "登录", Permission.LOGIN_CODE, BUTTON, ACTIVE);
  private final Permission read = Permission.restore(11L, 1L, null, "查询", "course:read", BUTTON, ACTIVE);
  private final PermissionCatalog catalog = new PermissionCatalog(List.of(login, other, read), Set.of(1L, 2L));
  private final RoleHierarchy roles = new RoleHierarchy(List.of(
      Role.restore(3L, "课程登录", "", ACTIVE, Set.of(), Set.of(10L)),
      Role.restore(4L, "业务查询", "", ACTIVE, Set.of(), Set.of(11L, 20L))));
  private final User user = User.restore(7L, "teacher", "教师", "1", "hash", 1L, ACTIVE, Set.of(3L, 4L));

  @Test
  @DisplayName("BE-R1-02 密码错误时优先拒绝认证，即使目标应用已停用也不签发令牌")
  void credentialsFirst() {
    app.changeStatus(DISABLED);
    when(passwords.matches("wrong", "hash")).thenReturn(false);
    assertThatThrownBy(() -> user.login("wrong", app, roles, catalog, passwords, tokens, EXPIRY))
        .isInstanceOfSatisfying(BusinessException.class,
            ex -> assertThat(ex.errorCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
    verifyNoInteractions(tokens);
  }

  @Test
  @DisplayName("BE-R7c-04、BE-R5l-03 其他应用的同名登录权限不能替代本应用授权")
  void loginIsApplicationSpecific() {
    when(passwords.matches("correct", "hash")).thenReturn(true);
    PermissionCatalog unregistered = new PermissionCatalog(List.of(other, read), Set.of(1L, 2L));
    user.revokeRoles(Set.of(3L));
    assertLoginDenied(unregistered);
    assertLoginDenied(catalog);
    user.grantRoles(Set.of(3L));
    login.changeStatus(DISABLED);
    assertLoginDenied(catalog);
    verifyNoInteractions(tokens);
  }

  @Test
  @DisplayName("BE-R7e-02、BE-R7e-05 账号或应用停用时拒绝登录，恢复后只签发目标应用的会话")
  void statusGatesLogin() {
    when(passwords.matches("correct", "hash")).thenReturn(true);
    app.changeStatus(DISABLED);
    assertLoginDenied(catalog);
    app.changeStatus(ACTIVE);
    user.changeStatus(DISABLED);
    assertLoginDenied(catalog);
    verifyNoInteractions(tokens);

    user.changeStatus(ACTIVE);
    when(tokens.issueToken(7L, "course", EXPIRY)).thenReturn(new TokenService.IssuedToken("sample", new byte[32]));
    LoginSession session = user.login("correct", app, roles, catalog, passwords, tokens, EXPIRY);
    assertThat(session.getUserId()).isEqualTo(7L);
    assertThat(session.getApplicationId()).isEqualTo(1L);
    assertThat(session.getExpiresAt()).isEqualTo(EXPIRY);
  }

  private void assertLoginDenied(PermissionCatalog permissions) {
    assertThat(user.canLogin(app, roles, permissions)).isFalse();
    assertThatThrownBy(() -> user.login("correct", app, roles, permissions, passwords, tokens, EXPIRY))
        .isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.errorCode()).isEqualTo(ErrorCode.FORBIDDEN));
  }

  @Test
  @DisplayName("BE-R5l-12、BE-R5l-13 撤销登录资格后，原会话仍能使用保留的业务权限")
  void loginAndOperationAreIndependent() {
    LoginSession session = LoginSession.restore(new byte[32], 7L, 1L, EXPIRY);
    List<Api> endpoints = List.of(
        Api.restore(30L, 1L, "read", RequestMethod.GET, "/courses", Set.of(11L)),
        Api.restore(31L, 2L, "read", RequestMethod.GET, "/courses", Set.of(20L)));
    assertThat(user.canLogin(app, roles, catalog)).isTrue();
    user.revokeRoles(Set.of(3L));
    assertThat(user.canLogin(app, roles, catalog)).isFalse();
    assertThat(session.authenticate(NOW, user, app)).isEqualTo(7L);
    assertThat(user.allowedOperations(app, roles, catalog, endpoints)).containsExactly("read");
    assertThat(user.allowedOperations(app, roles, catalog, endpoints, "read")).containsExactly("read");
    user.revokeRoles(Set.of(4L));
    assertThat(user.allowedOperations(app, roles, catalog, endpoints)).isEmpty();
  }

  @Test
  @DisplayName("BE-R7e-04 停用一个应用不改变同一角色在另一应用的有效权限")
  void isolateApplications() {
    BusinessApplication grades = BusinessApplication.restore(2L, "grades", "成绩", ACTIVE);
    assertThat(user.effectivePermissions(app, roles, catalog)).containsExactlyInAnyOrder(10L, 11L);
    assertThat(user.effectivePermissions(grades, roles, catalog)).containsExactly(20L);
    app.changeStatus(DISABLED);
    assertThat(user.effectivePermissions(app, roles, catalog)).isEmpty();
    assertThat(user.effectivePermissions(grades, roles, catalog)).containsExactly(20L);
  }

  @Test
  @DisplayName("BE-R9-05 两项业务授权分别可用，撤去最后一项才移出接口清单")
  void lastGrant() {
    Permission manage = Permission.restore(12L, 1L, null, "管理", "course:manage", BUTTON, ACTIVE);
    PermissionCatalog permissions = new PermissionCatalog(List.of(read, manage), Set.of(1L));
    RoleHierarchy access = new RoleHierarchy(List.of(
        Role.restore(3L, "查询", "", ACTIVE, Set.of(), Set.of(11L)),
        Role.restore(4L, "管理", "", ACTIVE, Set.of(), Set.of(12L))));
    Api endpoint = Api.restore(30L, 1L, "listCourses", RequestMethod.GET, "/courses", Set.of(11L, 12L));
    for (Set<Long> direct : List.of(Set.of(3L, 4L), Set.of(3L), Set.of(4L))) {
      user.replaceRoles(direct);
      assertThat(user.allowedOperations(app, access, permissions, List.of(endpoint))).containsExactly("listCourses");
      assertThat(endpoint.allows(1L, user.effectivePermissions(app, access, permissions))).isTrue();
    }
    user.replaceRoles(Set.of());
    assertThat(user.allowedOperations(app, access, permissions, List.of(endpoint))).isEmpty();
    assertThat(endpoint.allows(1L, user.effectivePermissions(app, access, permissions))).isFalse();
  }

  @Test
  @DisplayName("BE-R1-01 同一账号两个会话互相独立，注销后仅原会话失效")
  void logoutIsSessionSpecific() {
    LoginSession first = LoginSession.restore(new byte[] {1}, 7L, 1L, EXPIRY);
    LoginSession second = LoginSession.restore(new byte[] {2}, 7L, 1L, EXPIRY);
    assertThat(first.authenticate(NOW, user, app)).isEqualTo(7L);
    first.logout();

    assertThatThrownBy(() -> first.authenticate(NOW, user, app))
        .isInstanceOfSatisfying(BusinessException.class,
            ex -> assertThat(ex.errorCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
    assertThat(second.authenticate(NOW, user, app)).isEqualTo(7L);
  }

  @Test
  @DisplayName("BE-R1-05 未登记目标应用时仍先验密码，两种失败均不签发令牌")
  void missingApplication() {
    when(passwords.matches("correct", "hash")).thenReturn(true);
    assertThatThrownBy(() -> user.login("wrong", null, roles, catalog, passwords, tokens, EXPIRY))
        .isInstanceOfSatisfying(BusinessException.class,
            ex -> assertThat(ex.errorCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
    assertThatThrownBy(() -> user.login("correct", null, roles, catalog, passwords, tokens, EXPIRY))
        .isInstanceOfSatisfying(BusinessException.class,
            ex -> assertThat(ex.errorCode()).isEqualTo(ErrorCode.FORBIDDEN));
    verifyNoInteractions(tokens);
  }

  @Test
  @DisplayName("BE-R1-03、BE-R1-07 原会话仅在到期前且账号和应用均启用时有效，停用后恢复无需重新签发")
  void sessionStateAndExpiry() {
    LoginSession session = LoginSession.restore(new byte[] {1}, 7L, 1L, EXPIRY);
    Instant before = EXPIRY.minusMillis(1);
    assertThat(session.authenticate(before, user, app)).isEqualTo(7L);
    user.changeStatus(DISABLED);
    expectInvalid(session, before);
    user.changeStatus(ACTIVE);
    app.changeStatus(DISABLED);
    expectInvalid(session, before);
    app.changeStatus(ACTIVE);
    assertThat(session.authenticate(before, user, app)).isEqualTo(7L);
    expectInvalid(session, EXPIRY);
    expectInvalid(session, EXPIRY.plusMillis(1));
  }

  private void expectInvalid(LoginSession session, Instant now) {
    assertThatThrownBy(() -> session.authenticate(now, user, app))
        .isInstanceOfSatisfying(BusinessException.class,
            ex -> assertThat(ex.errorCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
  }
}
