package com.rbac2.unified;

import static com.rbac2.unified.service.port.common.ResourceStatus.ACTIVE;
import static com.rbac2.unified.service.port.common.ResourceStatus.DISABLED;
import static com.rbac2.unified.service.port.permission.PermissionType.BUTTON;
import static com.rbac2.unified.service.port.permission.PermissionType.MENU;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rbac2.unified.service.ddd.domain.model.Permission;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy.Assignment;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy.EffectivePermission;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import java.util.List;
import java.util.Set;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 直接在 DDD 角色图中验证继承路径、菜单依赖和不同身份可见的权限来源。 */
@DisplayName("角色继承与有效权限")
class RoleBusinessTest {
  private final Permission menu = Permission.restore(10L, 1L, null, "课程", "course:view", MENU, ACTIVE);
  private final Permission edit = Permission.restore(11L, 1L, 10L, "编辑", "course:edit", BUTTON, ACTIVE);
  private final Permission export = Permission.restore(12L, 1L, null, "导出", "course:export", BUTTON, ACTIVE);
  private final PermissionCatalog catalog = new PermissionCatalog(List.of(menu, edit, export), Set.of(1L));

  private static Role role(long id, Set<Long> parents, Long... permissions) {
    return Role.restore(id, "角色" + id, "", ACTIVE, parents, Set.of(permissions));
  }

  private static void assertConflict(ThrowingCallable change) {
    assertThatThrownBy(change)
        .isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.errorCode()).isEqualTo(ErrorCode.CONFLICT));
  }

  @Test
  @DisplayName("BE-R6-02 角色不能继承自己或后代，停用中间角色也不能成环")
  void rejectCycle() {
    Role root = role(1, Set.of());
    Role middle = role(2, Set.of(1L));
    Role leaf = role(3, Set.of(2L));
    RoleHierarchy hierarchy = new RoleHierarchy(List.of(root, middle, leaf));
    middle.changeStatus(DISABLED);

    for (long parent : List.of(1L, 2L, 3L)) {
      assertConflict(() -> root.configureParents(Set.of(parent), hierarchy));
      assertThat(root.getParentIds()).isEmpty();
    }
  }

  @Test
  @DisplayName("BE-R6-03、BE-R5j-03、BE-R5j-04 菱形继承按权限去重，停用一条路径后保留另一条")
  void diamondSources() {
    Role first = role(2, Set.of(4L));
    RoleHierarchy hierarchy = new RoleHierarchy(List.of(role(1, Set.of(2L, 3L)), first,
        role(3, Set.of(4L)), role(4, Set.of(), 12L)));
    Set<Long> direct = Set.of(1L);
    List<Long> left = List.of(1L, 2L, 4L);
    List<Long> right = List.of(1L, 3L, 4L);
    assertThat(hierarchy.permissionSources(direct, catalog, true)).singleElement().satisfies(source -> {
      assertThat(source.permissionId()).isEqualTo(12L);
      assertThat(source.effective()).isTrue();
      assertThat(source.rolePaths()).containsExactlyInAnyOrder(left, right);
    });

    first.changeStatus(DISABLED);
    assertThat(hierarchy.permissionSources(direct, catalog, true))
        .containsExactly(new EffectivePermission(12L, true, List.of(right)));
  }

  @Test
  @DisplayName("BE-R5j-05、BE-R5k-04 权限失效后管理者仍见配置路径，本人查不到该权限")
  void inactiveSources() {
    RoleHierarchy hierarchy = new RoleHierarchy(List.of(role(1, Set.of(2L, 3L)), role(2, Set.of(4L)),
        role(3, Set.of(4L)), role(4, Set.of(), 12L)));
    export.changeStatus(DISABLED);

    assertThat(hierarchy.permissionSources(Set.of(1L), catalog, true)).singleElement().satisfies(source -> {
      assertThat(source.permissionId()).isEqualTo(12L);
      assertThat(source.effective()).isFalse();
      assertThat(source.rolePaths()).containsExactlyInAnyOrder(List.of(1L, 2L, 4L), List.of(1L, 3L, 4L));
    });
    assertThat(hierarchy.permissionSources(Set.of(1L), catalog, false)).isEmpty();
  }

  @Test
  @DisplayName("BE-R5j-02、BE-R5j-06 停用继承途径不影响仍由用户直接持有的角色")
  void directRoleSurvives() {
    User user = User.restore(9L, "teacher", "教师", "1", "hash", 1L, ACTIVE, Set.of(1L, 2L));
    Role child = role(1, Set.of(2L));
    RoleHierarchy hierarchy = new RoleHierarchy(List.of(child, role(2, Set.of(), 12L)));
    assertThat(hierarchy.assignments(user)).contains(new Assignment(2L, true, true, true, true));
    assertThat(hierarchy.permissionSources(user, catalog, true, null)).singleElement().satisfies(source ->
        assertThat(source.rolePaths()).containsExactlyInAnyOrder(List.of(2L), List.of(1L, 2L)));

    child.changeStatus(DISABLED);
    assertThat(hierarchy.assignments(user)).contains(new Assignment(2L, true, true, true, false));
    assertThat(hierarchy.assignments(user, false)).containsExactly(new Assignment(2L, true, false, true, false));
    assertThat(hierarchy.effectivePermissions(user.getRoleIds(), catalog)).containsExactly(12L);
  }

  @Test
  @DisplayName("BE-R5j-07、BE-R5k-03、BE-R5k-05 本人按应用查询，同一权限仅保留有效来源")
  void filterSourcesByApplication() {
    Permission second = Permission.restore(20L, 2L, null, "导出", "course:export", BUTTON, ACTIVE);
    PermissionCatalog both = new PermissionCatalog(List.of(export, second), Set.of(1L, 2L));
    Role disabled = role(3, Set.of(), 12L);
    disabled.changeStatus(DISABLED);
    RoleHierarchy hierarchy = new RoleHierarchy(List.of(role(1, Set.of(), 12L, 20L), role(2, Set.of(1L)), disabled));
    User user = User.restore(9L, "teacher", "教师", "1", "hash", 1L, ACTIVE, Set.of(1L, 2L, 3L));
    assertThat(hierarchy.permissionSources(user, both, false, 1L)).singleElement().satisfies(source -> {
      assertThat(source.permissionId()).isEqualTo(12L);
      assertThat(source.rolePaths()).containsExactlyInAnyOrder(List.of(1L), List.of(2L, 1L));
    });
    assertThat(hierarchy.permissionSources(user, both, true, 2L))
        .extracting(EffectivePermission::permissionId).containsExactly(20L);
    assertThat(hierarchy.permissionSources(user, both, false, 2L))
        .extracting(EffectivePermission::permissionId).containsExactly(20L);
  }

  @Test
  @DisplayName("BE-R8-01 从父角色取得菜单后按钮可用，停用菜单不改变按钮状态")
  void inheritedMenu() {
    Role parent = role(1, Set.of(), 10L);
    Role child = role(2, Set.of(1L), 11L, 12L);
    RoleHierarchy hierarchy = new RoleHierarchy(List.of(parent, child));
    hierarchy.validateMenus(catalog);
    assertThat(hierarchy.effectivePermissions(Set.of(2L), catalog)).containsExactlyInAnyOrder(10L, 11L, 12L);

    menu.changeStatus(DISABLED);
    assertThat(edit.isActive()).isTrue();
    assertThat(hierarchy.effectivePermissions(Set.of(2L), catalog)).containsExactly(12L);
    menu.changeStatus(ACTIVE);
    assertThat(hierarchy.effectivePermissions(Set.of(2L), catalog)).containsExactlyInAnyOrder(10L, 11L, 12L);
  }

  @Test
  @DisplayName("BE-R8-06 两个直接角色不能拼出菜单和按钮，停用的角色也须满足菜单依赖")
  void separateMenuSources() {
    Role menuOwner = role(1, Set.of(), 10L);
    Role buttonOwner = role(2, Set.of(3L), 11L);
    Role parent = role(3, Set.of(), 10L);
    RoleHierarchy hierarchy = new RoleHierarchy(List.of(menuOwner, buttonOwner, parent));
    hierarchy.validateMenus(catalog);
    assertThat(hierarchy.effectivePermissions(Set.of(1L, 2L), catalog)).containsExactlyInAnyOrder(10L, 11L);
    parent.changeStatus(DISABLED);
    assertThat(hierarchy.effectivePermissions(Set.of(1L, 2L), catalog)).containsExactly(10L);

    buttonOwner.changeStatus(DISABLED);
    parent.configurePermissions(Set.of(), catalog);
    assertConflict(() -> hierarchy.validateMenus(catalog));
  }

  @Test
  @DisplayName("BE-R6-04 直接分配、父子关系和约束引用各自阻止删除角色")
  void roleReferences() {
    Role role = role(2, Set.of());
    assertConflict(() -> role.requireDeletable(true, false, false));
    assertConflict(() -> role.requireDeletable(false, true, false));
    assertConflict(() -> role.requireDeletable(false, false, true));
    Role child = role(3, Set.of(2L));
    assertConflict(() -> child.requireDeletable(false, false, false));
    role.requireDeletable(false, false, false);
  }

  /** 名称和描述任一包含关键字即可，状态条件始终需要满足。 */
  @Test
  @DisplayName("BE-R6-06 描述和名称均忽略大小写，角色状态单独参与筛选")
  void roleQueryByDescription() {
    Role editor = Role.restore(1L, "Teacher", "Course Editor", ACTIVE, Set.of(), Set.of());
    assertThat(editor.matchesQuery(ACTIVE, "TEA")).isTrue();
    assertThat(editor.matchesQuery(ACTIVE, "eDiT")).isTrue();
    assertThat(editor.matchesQuery(DISABLED, "edit")).isFalse();
    assertThat(editor.matchesQuery(ACTIVE, "manager")).isFalse();
    editor.changeStatus(DISABLED);
    assertThat(editor.matchesQuery(ACTIVE, "edit")).isFalse();
    assertThat(editor.matchesQuery(DISABLED, "edit")).isTrue();
  }

  /** 检查同一权限的三条来源，保留直接授权和通往同一祖先的两条独立路径。 */
  @Test
  @DisplayName("BE-R5j-12 直接授权叠加菱形继承只有一项权限，停用分支后只消失对应路径")
  void directAndDiamondSources() {
    Role via = role(2, Set.of(4L));
    RoleHierarchy hierarchy = new RoleHierarchy(List.of(role(1, Set.of(2L, 3L), 12L),
        via, role(3, Set.of(4L)), role(4, Set.of(), 12L)));
    Set<Long> direct = Set.of(1L);
    List<Long> own = List.of(1L);
    List<Long> left = List.of(1L, 2L, 4L);
    List<Long> right = List.of(1L, 3L, 4L);
    assertThat(hierarchy.permissionSources(direct, catalog, true)).singleElement().satisfies(permission -> {
      assertThat(permission.permissionId()).isEqualTo(12L);
      assertThat(permission.effective()).isTrue();
      assertThat(permission.rolePaths()).containsExactlyInAnyOrder(own, left, right);
    });
    via.changeStatus(DISABLED);
    assertThat(hierarchy.permissionSources(direct, catalog, true)).singleElement().satisfies(permission ->
        assertThat(permission.rolePaths()).containsExactlyInAnyOrder(own, right));
  }

  /** 菜单属于祖先，按钮属于孙角色，供检查继承图时使用，包括停用的孙角色。 */
  @Test
  @DisplayName("BE-R6-08 从祖先移除菜单时仍校验停用的后代，另有菜单来源时允许移除")
  void disabledDescendantMenu() {
    Role root = role(1, Set.of(), 10L);
    Role middle = role(2, Set.of(1L));
    Role leaf = role(3, Set.of(2L), 11L);
    leaf.changeStatus(DISABLED);
    RoleHierarchy hierarchy = new RoleHierarchy(List.of(root, middle, leaf));
    hierarchy.validateMenus(catalog);
    root.configurePermissions(Set.of(), catalog);
    assertConflict(() -> hierarchy.validateMenus(catalog));
    middle.configurePermissions(Set.of(10L), catalog);
    hierarchy.validateMenus(catalog);
    assertThat(leaf.isActive()).isFalse();
    assertThat(leaf.getPermissionIds()).containsExactly(11L);
  }
}
