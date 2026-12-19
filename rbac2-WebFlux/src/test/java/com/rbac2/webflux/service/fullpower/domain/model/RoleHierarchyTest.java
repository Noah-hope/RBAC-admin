package com.rbac2.webflux.service.fullpower.domain.model;

import static com.rbac2.webflux.service.port.common.ResourceStatus.ACTIVE;
import static com.rbac2.webflux.service.port.common.ResourceStatus.DISABLED;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 授权规则只使用内存快照，不启动 Spring。 */
class RoleHierarchyTest {
  private final BusinessApplication application = new BusinessApplication(1L, "center", ACTIVE);
  private final RoleHierarchy roles = new RoleHierarchy(List.of(
      new Role(1L, "教师", ACTIVE, Set.of(2L, 3L), Set.of(12L, 13L)),
      new Role(2L, "助教", ACTIVE, Set.of(4L), Set.of(13L, 14L)),
      new Role(3L, "旧岗位", DISABLED, Set.of(5L), Set.of(15L)),
      new Role(4L, "访客", ACTIVE, Set.of(), Set.of(11L, 13L)),
      new Role(5L, "学生", ACTIVE, Set.of(), Set.of(16L)),
      new Role(6L, "独立岗位", ACTIVE, Set.of(), Set.of(12L, 17L, 18L)),
      new Role(7L, "负责人", ACTIVE, Set.of(2L, 5L), Set.of(13L))));
  private final List<Permission> permissions = List.of(
      new Permission(11L, 1L, null, "view", ACTIVE),
      new Permission(12L, 1L, 11L, "edit", ACTIVE),
      new Permission(13L, 1L, null, "login", ACTIVE),
      new Permission(14L, 1L, null, "old", DISABLED),
      new Permission(15L, 1L, null, "legacy", ACTIVE),
      new Permission(16L, 1L, null, "download", ACTIVE),
      new Permission(17L, 2L, null, "another", ACTIVE),
      new Permission(18L, 1L, 14L, "old:edit", ACTIVE));
  private final PermissionCatalog catalog = new PermissionCatalog(application, permissions);

  @Test
  @DisplayName("多父多层继承按角色标识排序，停用父角色截断路径，其他路径仍生效")
  void multiplePaths() {
    assertThat(roles.roleNames(Set.of(1L))).containsExactly("教师", "助教", "访客");
    assertThat(roles.roleNames(Set.of(1L, 7L))).containsExactly("教师", "助教", "访客", "学生", "负责人");
    assertThat(roles.effectivePermissions(Set.of(1L, 7L), catalog)).containsExactlyInAnyOrder(11L, 12L, 13L, 16L);
    assertThat(roles.effectivePermissions(Set.of(3L), catalog)).isEmpty();
  }

  @Test
  @DisplayName("多直接角色不能拼接菜单和按钮，停用菜单和其他应用权限不生效")
  void separateGrants() {
    assertThat(roles.effectivePermissions(Set.of(4L, 6L), catalog)).containsExactlyInAnyOrder(11L, 13L);
    assertThat(roles.effectivePermissions(Set.of(1L), catalog)).containsExactlyInAnyOrder(11L, 12L, 13L);
    PermissionCatalog disabled = new PermissionCatalog(new BusinessApplication(1L, "center", DISABLED), permissions);
    assertThat(roles.effectivePermissions(Set.of(1L), disabled)).isEmpty();
    assertThat(roles.effectivePermissions(Set.of(), catalog)).isEmpty();
  }

  @Test
  @DisplayName("同应用接口任一关联满足即可访问，无关联或跨应用拒绝")
  void apiAccess() {
    Api api = new Api(1L, "CV", Set.of(12L, 13L));
    assertThat(api.allows(1L, Set.of(13L))).isTrue();
    assertThat(api.allows(2L, Set.of(13L))).isFalse();
    assertThat(api.allows(1L, Set.of(11L))).isFalse();
    assertThat(new Api(1L, "unbound", Set.of()).allows(1L, Set.of(13L))).isFalse();
  }
}
