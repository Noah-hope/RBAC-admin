package com.rbac2.unified.service.ddd.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy.Assignment;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy.Authorization;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy.Grant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 验证角色继承链、账号状态和权限状态共同决定的授权结果。 */
class RoleHierarchyAuthorizationTest {
  private final List<BusinessApplication> apps = List.of(
      new BusinessApplication(2L, "business", "业务系统"),
      new BusinessApplication(1L, "permission-center", "权限中心"));
  private final Permission read = new Permission(10, 2, null, "查看", "read", PermissionType.MENU);
  private final Permission edit = new Permission(11, 2, null, "编辑", "edit", PermissionType.MENU, false);
  private final PermissionCatalog catalog = new PermissionCatalog(List.of(
      read, edit,
      new Permission(1, 1, null, "本人权限", "permission:viewOwn", PermissionType.MENU),
      new Permission(2, 1, null, "提交", "request:submit", PermissionType.MENU),
      new Permission(3, 1, null, "撤回", "request:withdraw", PermissionType.MENU),
      new Permission(12, 2, null, "提交", "request:submit", PermissionType.MENU)));
  private final RoleHierarchy hierarchy = RoleHierarchy.of(List.of(
      new Role(3L, "子角色", "", RoleType.BUSINESS, Set.of(10L, 11L), Set.of(2L)),
      new Role(2L, "中间角色", "", RoleType.BUSINESS, Set.of(10L), Set.of(1L), ResourceStatus.DISABLED),
      new Role(1L, "祖先", "", RoleType.BUSINESS, Set.of(11L), Set.of())));

  /** 构造拥有指定直接角色的账号。 */
  private User user(UserStatus status, Long... roles) {
    return new User(1L, "test", "测试", 1L, "hash", status, Set.of(roles));
  }

  @Test
  @DisplayName("启用账号的配置保留停用链路，本人视图只显示有效授权")
  void activeUser() {
    User user = user(UserStatus.ACTIVE, 3L);
    Authorization all = hierarchy.userAuthorization(user, catalog, apps, true);
    Assignment child = new Assignment(3, "子角色", true, false, false, true);
    assertEquals(List.of(
        new Assignment(1, "祖先", false, true, false, false),
        new Assignment(2, "中间角色", false, true, false, false), child), all.roles());
    Grant live = new Grant(read, true, List.of(3L), List.of(), false);
    assertEquals(List.of(live, new Grant(edit, false, List.of(3L), List.of(1L), false)),
        all.applications().get(0).grants());
    Authorization mine = hierarchy.userAuthorization(user, catalog, apps, false);
    assertEquals(List.of(child), mine.roles());
    assertEquals(List.of(live), mine.applications().get(0).grants());
    assertEquals(all.applications().get(1), mine.applications().get(1));
  }

  @Test
  @DisplayName("停用账号保留全部配置来源，个人授权为空")
  void disabledUser() {
    User user = user(UserStatus.DISABLED, 3L);
    Authorization all = hierarchy.userAuthorization(user, catalog, apps, true);
    assertEquals(List.of(
        new Assignment(1, "祖先", false, true, false, false),
        new Assignment(2, "中间角色", false, true, false, false),
        new Assignment(3, "子角色", true, false, false, false)), all.roles());
    assertEquals(1, all.applications().size());
    assertEquals(List.of(
        new Grant(read, false, List.of(3L), List.of(2L), false),
        new Grant(edit, false, List.of(3L), List.of(1L), false)), all.applications().get(0).grants());
    assertEquals(new Authorization(List.of(), List.of()), hierarchy.userAuthorization(user, catalog, apps, false));
  }

  @Test
  @DisplayName("只有启用账号在权限中心获得三项默认权限，角色视图保留显式配置")
  void accountDefaults() {
    Authorization account = hierarchy.userAuthorization(user(UserStatus.ACTIVE), catalog, apps, false);
    assertEquals(List.of(new RoleHierarchy.ApplicationGrants(apps.get(1), catalog.permissionsIn(1).stream()
        .map(permission -> new Grant(permission, true, List.of(), List.of(), true)).toList())),
        account.applications());
    Authorization role = hierarchy.roleAuthorization(3, catalog, apps);
    assertEquals(List.of(new RoleHierarchy.ApplicationGrants(apps.get(0), List.of(
        new Grant(read, true, List.of(3L), List.of(), false),
        new Grant(edit, false, List.of(3L), List.of(1L), false)))), role.applications());
  }

  @Test
  @DisplayName("直接和继承来源分别升序排列，兼具两种身份的角色只列为直接来源")
  void sortedSources() {
    RoleHierarchy graph = RoleHierarchy.of(List.of(
        new Role(4L, "四", "", RoleType.BUSINESS, Set.of(10L), Set.of(3L, 2L)),
        new Role(3L, "三", "", RoleType.BUSINESS, Set.of(10L), Set.of(1L)),
        new Role(2L, "二", "", RoleType.BUSINESS, Set.of(10L), Set.of()),
        new Role(1L, "一", "", RoleType.BUSINESS, Set.of(10L), Set.of())));
    Authorization result = graph.userAuthorization(user(UserStatus.ACTIVE, 4L, 3L), catalog, apps, false);
    assertEquals(new Assignment(3, "三", true, true, true, true), result.roles().get(2));
    assertEquals(List.of(new Grant(read, true, List.of(3L, 4L), List.of(1L, 2L), false)),
        result.applications().get(0).grants());
  }
}
