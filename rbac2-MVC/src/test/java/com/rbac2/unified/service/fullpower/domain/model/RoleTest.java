package com.rbac2.unified.service.fullpower.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("FullPower 角色名称")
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
}
