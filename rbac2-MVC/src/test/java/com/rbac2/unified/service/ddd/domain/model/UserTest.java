package com.rbac2.unified.service.ddd.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.rbac2.unified.service.port.auth.TokenService;
import com.rbac2.unified.service.port.common.PasswordHasher;
import com.rbac2.unified.service.port.common.RequestMethod;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import com.rbac2.unified.service.port.permission.PermissionType;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("DDD 用户查询、启停、角色分配、登录资格与接口访问权限")
class UserTest {
  private final PasswordHasher hasher = mock(PasswordHasher.class);
  private final TokenService tokens = mock(TokenService.class);
  private final Instant expiry = Instant.parse("2030-01-01T00:00:00Z");
  private final User user = User.restore(1L, "alice", "甲", "123", "hash", 2L,
      ResourceStatus.ACTIVE, Set.of(3L));
  private final BusinessApplication app = BusinessApplication.restore(4L, "course", "课程", ResourceStatus.ACTIVE);
  private final RoleHierarchy roles = new RoleHierarchy(List.of(
      Role.restore(3L, "教师", null, ResourceStatus.ACTIVE, Set.of(), Set.of(5L))));
  private final PermissionCatalog catalog = new PermissionCatalog(List.of(Permission.restore(
      5L, 4L, null, "登录", "application:login", PermissionType.BUTTON, ResourceStatus.ACTIVE)), Set.of(4L));

  @Test
  @DisplayName("BE-R5a-06/07 用户须同时匹配状态、直接角色和账号或姓名关键字")
  void matchesQuery() {
    assertThat(user.matchesQuery(null, null, null)).isTrue();
    assertThat(user.matchesQuery(ResourceStatus.ACTIVE, 3L, "LIC")).isTrue();
    assertThat(user.matchesQuery(null, null, "甲")).isTrue();
    assertThat(user.matchesQuery(ResourceStatus.DISABLED, 3L, "甲")).isFalse();
    assertThat(user.matchesQuery(ResourceStatus.ACTIVE, 6L, "甲")).isFalse();
    assertThat(user.matchesQuery(ResourceStatus.ACTIVE, 3L, "123")).isFalse();

    user.changeStatus(ResourceStatus.DISABLED);
    assertThat(user.matchesQuery(ResourceStatus.DISABLED, 3L, "甲")).isTrue();
  }

  @Test
  @DisplayName("BE-R5f-01/02 用户仅在状态变化时返回 true，启停保留直接角色")
  void changeStatus() {
    assertThat(user.changeStatus(ResourceStatus.ACTIVE)).isFalse();
    assertThat(user.changeStatus(ResourceStatus.DISABLED)).isTrue();
    assertThat(user.isActive()).isFalse();
    assertThat(user.changeStatus(ResourceStatus.DISABLED)).isFalse();
    assertThat(user.getRoleIds()).containsExactly(3L);

    assertThat(user.changeStatus(ResourceStatus.ACTIVE)).isTrue();
    assertThat(user.isActive()).isTrue();
    assertThat(user.getRoleIds()).containsExactly(3L);
  }

  @Test
  @DisplayName("BE-R5h-02/03 全量替换或清空直接角色，仅在集合变化时返回 true")
  void replaceRoles() {
    assertThat(user.replaceRoles(Set.of(3L))).isFalse();
    assertThat(user.replaceRoles(Set.of(4L, 5L))).isTrue();
    assertThat(user.getRoleIds()).containsExactlyInAnyOrder(4L, 5L);
    assertThat(user.replaceRoles(Set.of(5L, 4L))).isFalse();

    assertThat(user.replaceRoles(Set.of())).isTrue();
    assertThat(user.getRoleIds()).isEmpty();
    assertThat(user.replaceRoles(Set.of())).isFalse();
  }

  @Test
  @DisplayName("BE-R5i-01/04 新增直接角色时返回 true，重复授予时返回 false")
  void grantRoles() {
    assertThat(user.grantRoles(Set.of(4L, 5L))).isTrue();
    assertThat(user.getRoleIds()).containsExactlyInAnyOrder(3L, 4L, 5L);
    assertThat(user.grantRoles(Set.of(4L, 5L))).isFalse();
  }

  @Test
  @DisplayName("BE-R5i-02/04 撤销已有直接角色时返回 true，重复撤销时返回 false")
  void revokeRoles() {
    user.replaceRoles(Set.of(3L, 4L, 5L));
    assertThat(user.revokeRoles(Set.of(3L, 4L))).isTrue();
    assertThat(user.getRoleIds()).containsExactly(5L);
    assertThat(user.revokeRoles(Set.of(3L, 4L))).isFalse();
  }

  @Test
  @DisplayName("BE-R5l-01/03/04 登录资格要求账号和应用启用且持有目标应用的登录权限")
  void canLogin() {
    assertThat(user.canLogin(app, roles, catalog)).isTrue();
    assertThat(user.canLogin(null, roles, catalog)).isFalse();
    app.changeStatus(ResourceStatus.DISABLED);
    assertThat(user.canLogin(app, roles, catalog)).isFalse();
    app.changeStatus(ResourceStatus.ACTIVE);
    user.changeStatus(ResourceStatus.DISABLED);
    assertThat(user.canLogin(app, roles, catalog)).isFalse();
    user.changeStatus(ResourceStatus.ACTIVE);
    user.revokeRoles(Set.of(3L));
    assertThat(user.canLogin(app, roles, catalog)).isFalse();
  }

  @Test
  @DisplayName("仅列出目标应用可访问的接口，继承权限可命中任一关联项，结果按标识排序")
  void allowedOperations() {
    RoleHierarchy hierarchy = new RoleHierarchy(List.of(
        Role.restore(3L, "教师", null, ResourceStatus.ACTIVE, Set.of(6L), Set.of()),
        Role.restore(6L, "课程成员", null, ResourceStatus.ACTIVE, Set.of(), Set.of(5L))));
    List<Api> endpoints = List.of(
        Api.restore(7L, 4L, "read", RequestMethod.GET, "/read", Set.of(5L, 8L)),
        Api.restore(8L, 4L, "edit", RequestMethod.PUT, "/edit", Set.of(8L)),
        Api.restore(9L, 4L, "login", RequestMethod.POST, "/login", Set.of(5L)),
        Api.restore(10L, 20L, "other", RequestMethod.GET, "/other", Set.of(5L)));

    assertThat(user.allowedOperations(app, hierarchy, catalog, endpoints)).containsExactly("login", "read");
    assertThat(user.allowedOperations(app, hierarchy, catalog, endpoints, "read")).containsExactly("read");
    assertThat(user.allowedOperations(app, hierarchy, catalog, endpoints, "edit")).isEmpty();
    assertThat(user.allowedOperations(app, hierarchy, catalog, endpoints, "other")).isEmpty();
    user.changeStatus(ResourceStatus.DISABLED);
    assertThat(user.allowedOperations(app, hierarchy, catalog, endpoints)).isEmpty();
    user.changeStatus(ResourceStatus.ACTIVE);
    app.changeStatus(ResourceStatus.DISABLED);
    assertThat(user.allowedOperations(app, hierarchy, catalog, endpoints)).isEmpty();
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
    app.changeStatus(ResourceStatus.DISABLED);
    reject("correct", ErrorCode.FORBIDDEN);
    app.changeStatus(ResourceStatus.ACTIVE);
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
  }

  private LoginSession login(String password) {
    return user.login(password, app, roles, catalog, hasher, tokens, expiry);
  }

  private void reject(String password, ErrorCode code) {
    assertThatThrownBy(() -> login(password)).isInstanceOfSatisfying(BusinessException.class,
        error -> assertThat(error.errorCode()).isEqualTo(code));
    verifyNoInteractions(tokens);
  }
}
