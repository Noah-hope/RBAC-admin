package com.rbac2.unified.service.fullpower.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.rbac2.unified.service.fullpower.domain.collaboration.RoleDependencies;
import com.rbac2.unified.service.port.common.ResourceStatus;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

@DisplayName("FullPower 角色")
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
  @DisplayName("角色按状态筛选，关键字忽略大小写匹配名称或描述")
  void matchesQuery() {
    Role role = Role.create("Course Admin", "Manage lessons");

    assertThat(role.matchesQuery(null, null)).isTrue();
    assertThat(role.matchesQuery(ResourceStatus.ACTIVE, "AdM")).isTrue();
    assertThat(role.matchesQuery(null, "LeSS")).isTrue();
    assertThat(role.matchesQuery(ResourceStatus.DISABLED, "Admin")).isFalse();
    assertThat(role.matchesQuery(ResourceStatus.ACTIVE, "Student")).isFalse();
  }

  @Test
  @DisplayName("停用角色仍可按状态查询，描述为空时只匹配名称")
  void matchesQueryWithoutDescription() {
    Role role = Role.restore(5L, "助教", null, ResourceStatus.DISABLED, Set.of(), Set.of());

    assertThat(role.matchesQuery(ResourceStatus.DISABLED, "")).isTrue();
    assertThat(role.matchesQuery(ResourceStatus.ACTIVE, "")).isFalse();
    assertThat(role.matchesQuery(null, "助")).isTrue();
    assertThat(role.matchesQuery(null, "管理")).isFalse();
  }

  @ParameterizedTest
  @EnumSource(ResourceStatus.class)
  @DisplayName("重复启停直接返回当前角色，跳过保存和授权校验")
  void unchangedStatus(ResourceStatus status) {
    RoleDependencies dependencies = mock(RoleDependencies.class);
    Role role = Role.restore(5L, "助教", null, status, Set.of(), Set.of()).attach(dependencies);

    assertThat(role.changeStatus(status)).isSameAs(role);
    verifyNoInteractions(dependencies);
  }
}
