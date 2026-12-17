package com.rbac2.unified.service.fullpower.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.permission.PermissionType;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AuthorizationTest {

  @Test
  @DisplayName("角色基数按用户去重，权限基数只统计直接授予的角色")
  void cardinality() {
    AuthorizationConstraints checks = new AuthorizationConstraints();
    Role parent = role(1, Set.of(), Set.of(5L));
    Role child = role(2, Set.of(1L), Set.of());
    Permission menu = Permission.restore(5L, 8L, null, "菜单", "view", PermissionType.MENU, ResourceStatus.ACTIVE);
    PermissionCatalog catalog = new PermissionCatalog(List.of(menu), Set.of(8L));
    User alice = User.restore(3L, "alice", "甲", "123", "hash", 1L, ResourceStatus.ACTIVE, Set.of(1L, 2L));
    User bob = User.restore(4L, "bob", "乙", "456", "hash", 1L, ResourceStatus.ACTIVE, Set.of(2L));
    List<AuthorizationRule> rules = List.of(
        AuthorizationRule.cardinality("用户限制", TargetType.UR, 1L, 1),
        AuthorizationRule.cardinality("角色限制", TargetType.RP, 5L, 1));
    checks.requireValid(rules, List.of(alice), List.of(parent, child), catalog);
    assertThatThrownBy(() -> checks.requireValid(rules, List.of(alice, bob), List.of(parent, child), catalog))
        .isInstanceOfSatisfying(BusinessException.class, error ->
            assertThat(error.violations()).extracting(BusinessException.ConstraintViolation::ruleName)
                .containsExactly("用户限制"));
    bob.changeStatus(ResourceStatus.DISABLED);
    child.configurePermissions(Set.of(5L), catalog);
    assertThatThrownBy(() -> checks.requireValid(rules, List.of(alice, bob), List.of(parent, child), catalog))
        .isInstanceOfSatisfying(BusinessException.class, error ->
            assertThat(error.violations()).extracting(BusinessException.ConstraintViolation::ruleName)
                .containsExactly("角色限制"));
  }

  @Test
  @DisplayName("按钮可通过继承取得菜单，菜单停用后按钮失效")
  void menus() {
    Permission menu = Permission.restore(1L, 9L, null, "菜单", "view", PermissionType.MENU, ResourceStatus.ACTIVE);
    Permission button = Permission.restore(2L, 9L, 1L, "按钮", "edit", PermissionType.BUTTON, ResourceStatus.ACTIVE);
    PermissionCatalog catalog = new PermissionCatalog(List.of(menu, button), Set.of(9L));
    assertThatThrownBy(() -> catalog.ensureMenusIncluded(Set.of(2L))).isInstanceOf(BusinessException.class);
    RoleHierarchy roles = new RoleHierarchy(List.of(role(1, Set.of(), Set.of(1L)), role(2, Set.of(1L), Set.of(2L))));
    roles.validateMenus(catalog);
    assertThat(roles.effectivePermissions(Set.of(2L), catalog)).containsExactlyInAnyOrder(1L, 2L);
    menu.changeStatus(ResourceStatus.DISABLED);
    assertThat(roles.effectivePermissions(Set.of(2L), catalog)).isEmpty();
    assertThat(roles.permissionSources(Set.of(2L), catalog, true)).hasSize(2);
  }

  private Role role(long id, Set<Long> parents, Set<Long> permissions) {
    return Role.restore(id, "角色", null, ResourceStatus.ACTIVE, parents, permissions);
  }

  @Test
  @DisplayName("菱形继承去重权限，保留两条路径，禁用中间节点后仅保留有效路径")
  void diamond() {
    Role a = role(1, Set.of(2L, 3L), Set.of());
    Role b = role(2, Set.of(4L), Set.of());
    Role c = role(3, Set.of(4L), Set.of());
    Role d = role(4, Set.of(), Set.of(7L));
    Permission p = Permission.restore(7L, 5L, null, "登录", "application:login",
        PermissionType.BUTTON, ResourceStatus.ACTIVE);
    PermissionCatalog catalog = new PermissionCatalog(List.of(p), Set.of(5L));
    RoleHierarchy tree = new RoleHierarchy(List.of(a, b, c, d));
    assertThat(tree.effectivePermissions(Set.of(1L), catalog)).containsExactly(7L);
    assertThat(tree.permissionSources(Set.of(1L), catalog, false).getFirst().rolePaths()).hasSize(2);
    b.changeStatus(ResourceStatus.DISABLED);
    assertThat(tree.permissionSources(Set.of(1L), catalog, false).getFirst().rolePaths())
        .containsExactly(List.of(1L, 3L, 4L));
    assertThatThrownBy(() -> tree.validateInheritance(4L, Set.of(1L))).isInstanceOf(BusinessException.class);
  }

  @Test
  @DisplayName("约束按最终授权集合校验，互斥与共现分别报告")
  void policies() {
    AuthorizationConstraints checks = new AuthorizationConstraints();
    AuthorizationRule first = AuthorizationRule.mutex("互斥", TargetType.UR, Set.of(1L, 2L));
    AuthorizationRule second = AuthorizationRule.requires("依赖", TargetType.UR, 1L, Set.of(3L));
    assertThat(checks.validateAuthorization(List.of(first, second), TargetType.UR,
        Map.of(9L, Set.of(1L, 2L)), Map.of())).hasSize(2);
    assertThatThrownBy(() -> checks.validateConfiguration(List.of(second,
        AuthorizationRule.requires("成环", TargetType.UR, 3L, Set.of(1L)))))
        .isInstanceOf(BusinessException.class);
  }
}
