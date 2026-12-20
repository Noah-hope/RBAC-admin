package com.rbac2.unified.service.ddd.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import com.rbac2.unified.service.port.permission.PermissionType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("DDD 权限配置")
class PermissionTest {
  private final Permission menu = Permission.restore(
      1L, 10L, null, "课程", "course:view", PermissionType.MENU, ResourceStatus.ACTIVE);
  private final Permission button = Permission.restore(
      2L, 10L, 1L, "编辑", "course:edit", PermissionType.BUTTON, ResourceStatus.ACTIVE);

  @Test
  @DisplayName("登录权限只能新建为独立按钮，之后也不能挂到菜单下")
  void standaloneLogin() {
    rejected(() -> Permission.create(10L, "登录", "application:login", PermissionType.MENU, null),
        ErrorCode.CONFLICT);
    rejected(() -> Permission.create(10L, "登录", "application:login", PermissionType.BUTTON, menu),
        ErrorCode.CONFLICT);
    Permission login = Permission.create(10L, "登录", "application:login", PermissionType.BUTTON, null);
    assertThat(login.isActive()).isTrue();
    rejected(() -> login.changeMenu(menu), ErrorCode.CONFLICT);
    assertThat(login.getParentId()).isNull();
  }

  @Test
  @DisplayName("修改标识或类型时校验登录权限，拒绝后保留原配置")
  void rejectInvalidLoginUpdates() {
    rejected(() -> button.updateBasicInfo("登录", "application:login", PermissionType.BUTTON, false),
        ErrorCode.CONFLICT);
    assertThat(button.getCode()).isEqualTo("course:edit");
    assertThat(button.getParentId()).isEqualTo(1L);
    Permission login = Permission.create(10L, "登录", "application:login", PermissionType.BUTTON, null);
    rejected(() -> login.updateBasicInfo("菜单", "application:login", PermissionType.MENU, false),
        ErrorCode.CONFLICT);
    assertThat(login.isButton()).isTrue();
    assertThat(login.getName()).isEqualTo("登录");
  }

  @Test
  @DisplayName("权限启停仅在状态实际改变时返回 true")
  void changeStatus() {
    assertThat(button.changeStatus(ResourceStatus.ACTIVE)).isFalse();
    assertThat(button.changeStatus(ResourceStatus.DISABLED)).isTrue();
    assertThat(button.isActive()).isFalse();
    assertThat(button.changeStatus(ResourceStatus.DISABLED)).isFalse();
    assertThat(button.changeStatus(ResourceStatus.ACTIVE)).isTrue();
    assertThat(button.isActive()).isTrue();
  }

  @Test
  @DisplayName("设置、更换和取消所属菜单时返回 true，菜单不变仍更新基本信息")
  void updateReportsMenuChange() {
    Permission otherMenu = Permission.restore(
        3L, 10L, null, "选课", "select:view", PermissionType.MENU, ResourceStatus.ACTIVE);

    assertThat(button.update("修改", "course:modify", PermissionType.BUTTON, menu, false)).isFalse();
    assertThat(button.getName()).isEqualTo("修改");
    assertThat(button.getCode()).isEqualTo("course:modify");
    assertThat(button.update("修改", "course:modify", PermissionType.BUTTON, otherMenu, false)).isTrue();
    assertThat(button.getParentId()).isEqualTo(3L);
    assertThat(button.update("修改", "course:modify", PermissionType.BUTTON, null, false)).isTrue();
    assertThat(button.update("修改", "course:modify", PermissionType.BUTTON, null, false)).isFalse();
    assertThat(button.update("修改", "course:modify", PermissionType.BUTTON, menu, false)).isTrue();
  }

  @Test
  @DisplayName("同时修改标识和菜单时以最终配置为准，失败不会留下部分修改")
  void updateLoginAndMenuTogether() {
    rejected(() -> button.update("登录", "application:login", PermissionType.BUTTON, menu, false),
        ErrorCode.CONFLICT);
    assertThat(button.getName()).isEqualTo("编辑");
    assertThat(button.getCode()).isEqualTo("course:edit");
    assertThat(button.getParentId()).isEqualTo(1L);

    button.update("登录", "application:login", PermissionType.BUTTON, null, false);
    assertThat(button.getCode()).isEqualTo("application:login");
    assertThat(button.getParentId()).isNull();
    button.update("编辑", "course:edit", PermissionType.BUTTON, menu, false);
    assertThat(button.getParentId()).isEqualTo(1L);
    button.updateBasicInfo("课程设置", "course:settings", PermissionType.MENU, false);
    assertThat(button.isMenu()).isTrue();
    assertThat(button.getParentId()).isNull();
  }

  @Test
  @DisplayName("跨应用或未登记的菜单视为不存在，同应用内非法的上下级关系为冲突")
  void menuErrors() {
    Permission foreign = Permission.restore(
        3L, 20L, null, "成绩", "grade:view", PermissionType.MENU, ResourceStatus.ACTIVE);
    Permission unsaved = Permission.create(10L, "选课", "select:view", PermissionType.MENU, null);
    rejected(() -> button.changeMenu(foreign), ErrorCode.NOT_FOUND);
    rejected(() -> button.changeMenu(unsaved), ErrorCode.NOT_FOUND);
    rejected(() -> button.changeMenu(button), ErrorCode.CONFLICT);
    rejected(() -> menu.changeMenu(button), ErrorCode.CONFLICT);
    rejected(() -> Permission.create(10L, "新增", "course:add", PermissionType.BUTTON, button),
        ErrorCode.CONFLICT);
    rejected(() -> menu.updateBasicInfo("课程", "course:view", PermissionType.BUTTON, true),
        ErrorCode.CONFLICT);
    assertThat(menu.isMenu()).isTrue();
    assertThat(button.getParentId()).isEqualTo(1L);
  }

  private void rejected(Runnable action, ErrorCode code) {
    assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,
        error -> assertThat(error.errorCode()).isEqualTo(code));
  }
}
