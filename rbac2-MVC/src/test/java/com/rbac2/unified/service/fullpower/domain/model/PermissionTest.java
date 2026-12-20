package com.rbac2.unified.service.fullpower.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.rbac2.unified.service.fullpower.domain.collaboration.PermissionDependencies;
import com.rbac2.unified.service.fullpower.domain.repository.ApiRepository;
import com.rbac2.unified.service.fullpower.domain.repository.PermissionRepository;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import com.rbac2.unified.service.port.permission.PermissionType;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

@DisplayName("FullPower 权限配置")
class PermissionTest {
  private final Permission menu = Permission.restore(
      1L, 10L, null, "课程", "course:view", PermissionType.MENU, ResourceStatus.ACTIVE);
  private final Permission button = Permission.restore(
      2L, 10L, 1L, "编辑", "course:edit", PermissionType.BUTTON, ResourceStatus.ACTIVE);

  @ParameterizedTest
  @EnumSource(ResourceStatus.class)
  @DisplayName("重复启停直接返回当前权限，跳过保存和授权校验")
  void unchangedStatus(ResourceStatus status) {
    PermissionDependencies dependencies = mock(PermissionDependencies.class);
    Permission permission = Permission.restore(
        2L, 10L, 1L, "编辑", "course:edit", PermissionType.BUTTON, status).attach(dependencies);

    assertThat(permission.changeStatus(status)).isSameAs(permission);
    verifyNoInteractions(dependencies);
  }

  @Test
  @DisplayName("新增和修改在加载菜单及接口前拒绝同应用的重复权限标识")
  void rejectDuplicateCodeBeforeLinks() {
    PermissionRepository permissions = mock(PermissionRepository.class);
    ApiRepository apis = mock(ApiRepository.class);
    PermissionDependencies dependencies = mock(PermissionDependencies.class);
    when(dependencies.permissions()).thenReturn(permissions);
    when(dependencies.apis()).thenReturn(apis);
    when(permissions.findByApplicationIdAndCode(10L, "course:view")).thenReturn(Optional.of(menu));

    Permission candidate = Permission.create(10L, "查看", "course:view", PermissionType.BUTTON);
    rejected(() -> candidate.attach(dependencies).configureAndSave(999L, List.of(999L)), ErrorCode.CONFLICT);
    rejected(() -> button.attach(dependencies).update("查看", "course:view", PermissionType.BUTTON, 999L,
        List.of(999L)), ErrorCode.CONFLICT);

    assertThat(button.getCode()).isEqualTo("course:edit");
    verify(permissions, never()).findById(999L);
    verifyNoInteractions(apis);
  }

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
