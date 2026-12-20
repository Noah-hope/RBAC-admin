package com.rbac2.unified.service.ddd.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbac2.unified.service.port.common.ResourceStatus;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("DDD 角色")
class RoleTest {
  @Test
  @DisplayName("创建和修改角色时去除名称首尾空白，保留内部空格和原说明")
  void normalizeName() {
    Role role = Role.create("　课程 管理员 ", " 说明 ");
    assertThat(role.getName()).isEqualTo("课程 管理员");
    assertThat(role.getDescription()).isEqualTo(" 说明 ");

    role.updateBasicInfo(" 助教　", " 新说明 ");
    assertThat(role.getName()).isEqualTo("助教");
    assertThat(role.getDescription()).isEqualTo(" 新说明 ");
  }

  @Test
  @DisplayName("角色须匹配指定状态，关键字忽略大小写匹配名称或描述")
  void matchesQuery() {
    Role role = Role.create("Course Admin", "Manage lessons");

    assertThat(role.matchesQuery(null, null)).isTrue();
    assertThat(role.matchesQuery(ResourceStatus.ACTIVE, "AdM")).isTrue();
    assertThat(role.matchesQuery(null, "LeSS")).isTrue();
    assertThat(role.matchesQuery(ResourceStatus.DISABLED, "Admin")).isFalse();
    assertThat(role.matchesQuery(ResourceStatus.ACTIVE, "Student")).isFalse();

    role.changeStatus(ResourceStatus.DISABLED);
    assertThat(role.matchesQuery(ResourceStatus.DISABLED, "")).isTrue();
    assertThat(role.matchesQuery(ResourceStatus.ACTIVE, "")).isFalse();
  }

  @Test
  @DisplayName("角色描述为空时只匹配名称")
  void matchesQueryWithoutDescription() {
    Role role = Role.create("助教", null);

    assertThat(role.matchesQuery(null, "助")).isTrue();
    assertThat(role.matchesQuery(null, "管理")).isFalse();
  }

  @Test
  @DisplayName("角色仅在状态变化时返回 true，启停保留父角色和直接权限")
  void changeStatus() {
    Role role = Role.restore(5L, "教师", null, ResourceStatus.ACTIVE, Set.of(2L), Set.of(8L));

    assertThat(role.changeStatus(ResourceStatus.ACTIVE)).isFalse();
    assertThat(role.changeStatus(ResourceStatus.DISABLED)).isTrue();
    assertThat(role.isActive()).isFalse();
    assertThat(role.changeStatus(ResourceStatus.DISABLED)).isFalse();
    assertThat(role.changeStatus(ResourceStatus.ACTIVE)).isTrue();
    assertThat(role.isActive()).isTrue();
    assertThat(role.getParentIds()).containsExactly(2L);
    assertThat(role.getPermissionIds()).containsExactly(8L);
  }
}
