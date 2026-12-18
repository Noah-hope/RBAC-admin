package com.rbac2.unified.service.structured.permission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.rbac2.unified.service.port.common.Authorization;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import com.rbac2.unified.service.port.permission.PermissionType;
import com.rbac2.unified.service.port.permission.PermissionUseCase;
import com.rbac2.unified.service.port.permission.command.ConfigurePermissionCommand;
import com.rbac2.unified.service.port.permission.result.PermissionResult;
import com.rbac2.unified.service.structured.constraint.StructuredConstraints;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** 使用真实仓储验证菜单归属和接口关联，单独核对角色校验的调用时机。 */
@DataJpaTest(showSql = false, properties = {
    "spring.flyway.enabled=false", "spring.test.database.replace=none",
    "spring.datasource.url=jdbc:h2:mem:structuredPermissions;MODE=MySQL",
    "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
@Import(StructuredPermissionService.class)
class StructuredPermissionServiceTest {
  @Autowired
  private PermissionUseCase permissions;
  @Autowired
  private JdbcTemplate jdbc;
  @MockitoBean
  private Authorization authorization;
  @MockitoBean
  private StructuredConstraints constraints;

  @BeforeEach
  void prepare() {
    when(authorization.canAccessApi(anyString())).thenReturn(true);
    jdbc.update("""
        insert into sys_application(id, code, name, status) values
        (1, 'course', '课程', 'ACTIVE'), (2, 'grade', '成绩', 'ACTIVE')
        """);
    jdbc.update("""
        insert into sys_api(id, application_id, operation_id, http_method, path) values
        (1, 1, 'read', 'GET', '/courses'), (2, 1, 'edit', 'PUT', '/courses'),
        (3, 2, 'list', 'GET', '/grades')
        """);
  }

  @Test
  @DisplayName("新增菜单、独立按钮和菜单下按钮均不校验存量授权，接口关联可替换和清空")
  void createAndReplaceLinks() {
    Long menu = createMenu(1L, "course");
    PermissionResult item = permissions.createPermission(1L, button(menu, 1L));
    permissions.createPermission(1L, new ConfigurePermissionCommand(
        "登录", "application:login", PermissionType.BUTTON, null, List.of()));
    assertThat(item.status()).isEqualTo(ResourceStatus.ACTIVE);
    assertThat(permissions.getPermission(1L, item.id()).parentId()).isEqualTo(menu);
    assertThat(permissions.getPermission(1L, item.id()).apiIds()).containsExactly(1L);
    permissions.updatePermission(1L, item.id(), button(menu, 2L, 1L));
    assertThat(permissions.getPermission(1L, item.id()).apiIds()).containsExactly(1L, 2L);
    permissions.updatePermission(1L, item.id(), button(menu));
    assertThat(permissions.getPermission(1L, item.id()).apiIds()).isEmpty();
    verifyNoInteractions(constraints);
  }

  @Test
  @DisplayName("已有按钮设置、更换、取消菜单和启停权限均须校验授权")
  void validateExistingPermissionChanges() {
    Long first = createMenu(1L, "first");
    Long second = createMenu(1L, "second");
    Long id = permissions.createPermission(1L, button(null)).id();
    permissions.updatePermission(1L, id, button(first));
    verify(constraints).validateRolePermissions();
    permissions.updatePermission(1L, id, button(second));
    verify(constraints, times(2)).validateRolePermissions();
    permissions.updatePermission(1L, id, button(null));
    verify(constraints, times(3)).validateRolePermissions();
    permissions.changePermissionStatus(1L, id, ResourceStatus.DISABLED);
    verify(constraints, times(4)).validateRolePermissions();
    permissions.changePermissionStatus(1L, id, ResourceStatus.ACTIVE);
    verify(constraints, times(5)).validateRolePermissions();
  }

  @Test
  @DisplayName("新增按钮仍拒绝不存在的菜单、跨应用菜单、按钮作为上级和无效接口")
  void validateNewButton() {
    Long foreign = createMenu(2L, "grades");
    Long standalone = permissions.createPermission(1L, new ConfigurePermissionCommand(
        "查看", "course:view", PermissionType.BUTTON, null, List.of())).id();
    rejectCreation(button(999L), ErrorCode.NOT_FOUND);
    rejectCreation(button(foreign), ErrorCode.NOT_FOUND);
    rejectCreation(button(standalone), ErrorCode.CONFLICT);
    rejectCreation(button(null, 999L), ErrorCode.NOT_FOUND);
    rejectCreation(button(null, 3L), ErrorCode.CONFLICT);
    assertThat(permissions.listPermissions(1L)).hasSize(1);
    verifyNoInteractions(constraints);
  }

  @Test
  @DisplayName("拒绝无权新增，登录权限只能是独立按钮，有下属按钮的菜单不可删除")
  void protectMenu() {
    Long menu = createMenu(1L, "menu");
    rejectCreation(new ConfigurePermissionCommand(
        "登录", "application:login", PermissionType.BUTTON, menu, List.of()), ErrorCode.CONFLICT);
    permissions.createPermission(1L, button(menu));
    assertThatThrownBy(() -> permissions.deletePermission(1L, menu))
        .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.CONFLICT));
    when(authorization.canAccessApi("createPermission")).thenReturn(false);
    rejectCreation(new ConfigurePermissionCommand(
        "查看", "course:view", PermissionType.BUTTON, null, List.of()), ErrorCode.FORBIDDEN);
    assertThat(permissions.listPermissions(1L)).hasSize(2);
  }

  private Long createMenu(Long applicationId, String code) {
    return permissions.createPermission(applicationId,
        new ConfigurePermissionCommand("菜单", code, PermissionType.MENU, null, List.of())).id();
  }

  private ConfigurePermissionCommand button(Long menuId, Long... apiIds) {
    return new ConfigurePermissionCommand("修改课程", "course:edit", PermissionType.BUTTON, menuId, List.of(apiIds));
  }

  private void rejectCreation(ConfigurePermissionCommand command, ErrorCode expected) {
    assertThatThrownBy(() -> permissions.createPermission(1L, command))
        .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(expected));
  }
}
