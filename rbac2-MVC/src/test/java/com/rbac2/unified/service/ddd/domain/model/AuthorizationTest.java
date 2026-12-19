package com.rbac2.unified.service.ddd.domain.model;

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
  @DisplayName("授权规则仅在启用且约束对象类型匹配时适用")
  void appliesTo() {
    AuthorizationRule userLimit = AuthorizationRule.cardinality("用户限制", TargetType.UR, 1L, 1);
    AuthorizationRule roleLimit = AuthorizationRule.cardinality("角色限制", TargetType.RP, 5L, 1);

    assertThat(userLimit.appliesTo(TargetType.UR)).isTrue();
    assertThat(userLimit.appliesTo(TargetType.RP)).isFalse();
    assertThat(roleLimit.appliesTo(TargetType.RP)).isTrue();
    assertThat(roleLimit.appliesTo(TargetType.UR)).isFalse();

    userLimit.changeStatus(ResourceStatus.DISABLED);
    assertThat(userLimit.appliesTo(TargetType.UR)).isFalse();
    assertThat(userLimit.references(TargetType.UR, 1L)).isTrue();
  }

  @Test
  @DisplayName("角色基数按用户去重，权限基数只统计直接授予的角色")
  void cardinality() {
    AuthorizationConstraints checks = new AuthorizationConstraints(List.of(new CardinalityPolicy()));
    Role parent = role(1, Set.of(), Set.of(5L));
    Role child = role(2, Set.of(1L), Set.of());
    Permission menu = Permission.restore(5L, 8L, null, "菜单", "view", PermissionType.MENU, ResourceStatus.ACTIVE);
    PermissionCatalog catalog = new PermissionCatalog(List.of(menu), Set.of(8L));
    User alice = User.restore(3L, "alice", "甲", "123", "hash", 1L, ResourceStatus.ACTIVE, Set.of(1L, 2L));
    User bob = User.restore(4L, "bob", "乙", "456", "hash", 1L, ResourceStatus.ACTIVE, Set.of(2L));
    AuthorizationRule userLimit = AuthorizationRule.cardinality("用户限制", TargetType.UR, 1L, 1);
    AuthorizationRule roleLimit = AuthorizationRule.cardinality("角色限制", TargetType.RP, 5L, 1);
    List<AuthorizationRule> rules = List.of(userLimit, roleLimit);
    List<Role> roles = List.of(parent, child);
    List<User> users = List.of(alice, bob);

    assertThat(checks.cardinalityHolders(userLimit, users, roles)).containsExactlyInAnyOrder(3L, 4L);
    assertThat(checks.cardinalityHolders(roleLimit, List.of(), roles)).containsExactly(1L);
    checks.requireValid(rules, List.of(alice), roles, catalog);
    assertThatThrownBy(() -> checks.requireValid(rules, users, roles, catalog))
        .isInstanceOfSatisfying(BusinessException.class, error ->
            assertThat(error.violations()).extracting(BusinessException.ConstraintViolation::ruleName)
                .containsExactly("用户限制"));
    bob.changeStatus(ResourceStatus.DISABLED);
    assertThat(checks.cardinalityHolders(userLimit, users, roles)).containsExactly(3L);
    checks.requireValid(rules, users, roles, catalog);
    child.configurePermissions(Set.of(5L), catalog);
    child.changeStatus(ResourceStatus.DISABLED);
    assertThat(checks.cardinalityHolders(roleLimit, List.of(), roles)).containsExactlyInAnyOrder(1L, 2L);
    assertThatThrownBy(() -> checks.requireValid(rules, users, roles, catalog))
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
  @DisplayName("BE-R5j-06 / BE-R5k-04 继承失效时管理者仍可见配置，本人只看到生效的直接角色")
  void assignmentVisibility() {
    Role child = role(1L, Set.of(2L), Set.of());
    Role parent = role(2L, Set.of(), Set.of());
    RoleHierarchy hierarchy = new RoleHierarchy(List.of(child, parent));
    User user = User.restore(3L, "alice", "甲", "123", "hash", 1L, ResourceStatus.ACTIVE, Set.of(1L, 2L));

    assertThat(hierarchy.assignments(user, false)).contains(
        new RoleHierarchy.Assignment(2L, true, true, true, true));
    child.changeStatus(ResourceStatus.DISABLED);
    assertThat(hierarchy.assignments(user, true)).containsExactly(
        new RoleHierarchy.Assignment(1L, true, false, false, false),
        new RoleHierarchy.Assignment(2L, true, true, true, false));
    assertThat(hierarchy.assignments(user, false)).containsExactly(
        new RoleHierarchy.Assignment(2L, true, false, true, false));

    user.changeStatus(ResourceStatus.DISABLED);
    assertThat(hierarchy.assignments(user, false)).isEmpty();
    assertThat(hierarchy.assignments(user, true)).hasSize(2).noneMatch(RoleHierarchy.Assignment::effective);
  }

  @Test
  @DisplayName("BE-R5j-07 / BE-R5k-05 按应用筛选权限来源，停用应用的配置仅管理者可见")
  void permissionSourcesByApplication() {
    RoleHierarchy hierarchy = new RoleHierarchy(List.of(
        role(1L, Set.of(2L), Set.of(5L)), role(2L, Set.of(), Set.of(6L))));
    User user = User.restore(3L, "alice", "甲", "123", "hash", 1L, ResourceStatus.ACTIVE, Set.of(1L));
    Permission first = Permission.restore(5L, 8L, null, "查看", "view", PermissionType.BUTTON, ResourceStatus.ACTIVE);
    Permission second = Permission.restore(6L, 9L, null, "查看", "view", PermissionType.BUTTON, ResourceStatus.ACTIVE);
    PermissionCatalog catalog = new PermissionCatalog(List.of(first, second), Set.of(8L, 9L));

    assertThat(hierarchy.permissionSources(user, catalog, false, null))
        .extracting(RoleHierarchy.EffectivePermission::permissionId).containsExactlyInAnyOrder(5L, 6L);
    assertThat(hierarchy.permissionSources(user, catalog, false, 8L))
        .containsExactly(new RoleHierarchy.EffectivePermission(5L, true, List.of(List.of(1L))));
    assertThat(hierarchy.permissionSources(user, catalog, true, 9L))
        .containsExactly(new RoleHierarchy.EffectivePermission(6L, true, List.of(List.of(1L, 2L))));

    PermissionCatalog disabled = new PermissionCatalog(List.of(first, second), Set.of(8L));
    RoleHierarchy.EffectivePermission configured = new RoleHierarchy.EffectivePermission(
        6L, false, List.of(List.of(1L, 2L)));
    assertThat(hierarchy.permissionSources(user, disabled, false, 9L)).isEmpty();
    assertThat(hierarchy.permissionSources(user, disabled, true, 9L)).containsExactly(configured);
    assertThat(hierarchy.permissionSources(1L, disabled, 9L)).containsExactly(configured);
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
  @DisplayName("角色基数改为权限互斥后，保留规则 ID 并按新关系和策略校验")
  void changeConstraintPolicyAndTarget() {
    AuthorizationRule rule = AuthorizationRule.restore(7L, "角色上限", "CARDINALITY", TargetType.UR,
        ResourceStatus.ACTIVE, 1, Set.of(new AuthorizationRule.Member(1L, AuthorizationRule.MemberKind.MEMBER)));
    AuthorizationRule mutex = AuthorizationRule.mutex("权限互斥", TargetType.RP, Set.of(2L, 3L));
    rule.update(mutex.getName(), mutex.getKind(), mutex.getTargetType(), mutex.getMaxCount(), mutex.getMembers());

    assertThat(rule.getId()).isEqualTo(7L);
    assertThat(rule.isActive()).isTrue();
    assertThat(rule.getMaxCount()).isNull();
    assertThat(rule.getMembers()).isEqualTo(mutex.getMembers());
    assertThat(rule.references(TargetType.UR, 2L)).isFalse();
    assertThat(rule.references(TargetType.RP, 2L)).isTrue();

    AuthorizationConstraints checks = new AuthorizationConstraints(
        List.of(new CardinalityPolicy(), new MutualExclusionPolicy()));
    checks.validateConfiguration(List.of(rule));
    Map<Long, Set<Long>> grants = Map.of(9L, Set.of(2L, 3L));
    assertThat(checks.validateAuthorization(List.of(rule), TargetType.UR, grants, Map.of())).isEmpty();
    assertThat(checks.validateAuthorization(List.of(rule), TargetType.RP, grants, Map.of()))
        .extracting(BusinessException.ConstraintViolation::ruleName).containsExactly("权限互斥");
  }

  @Test
  @DisplayName("约束按最终授权集合校验，互斥与共现分别报告")
  void policies() {
    AuthorizationConstraints checks = new AuthorizationConstraints(
        List.of(new MutualExclusionPolicy(), new CooccurrencePolicy()));
    AuthorizationRule first = AuthorizationRule.mutex("互斥", TargetType.UR, Set.of(1L, 2L));
    AuthorizationRule second = AuthorizationRule.requires("依赖", TargetType.UR, 1L, Set.of(3L));
    assertThat(checks.validateAuthorization(List.of(first, second), TargetType.UR,
        Map.of(9L, Set.of(1L, 2L)), Map.of())).hasSize(2);
    assertThatThrownBy(() -> checks.validateConfiguration(List.of(second,
        AuthorizationRule.requires("成环", TargetType.UR, 3L, Set.of(1L)))))
        .isInstanceOf(BusinessException.class);
  }
}
