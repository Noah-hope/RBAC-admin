package com.rbac2.unified;

import static com.rbac2.unified.service.port.common.RequestMethod.GET;
import static com.rbac2.unified.service.port.common.RequestMethod.POST;
import static com.rbac2.unified.service.port.common.ResourceStatus.ACTIVE;
import static com.rbac2.unified.service.port.permission.PermissionType.BUTTON;
import static com.rbac2.unified.service.port.permission.PermissionType.MENU;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rbac2.unified.service.fullpower.domain.model.Api;
import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.unified.service.fullpower.domain.model.Permission;
import com.rbac2.unified.service.fullpower.domain.model.PermissionCatalog;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import java.util.List;
import java.util.Set;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** FullPower 领域对象的目录规则，涵盖应用、菜单、按钮与接口之间的引用。 */
@DisplayName("应用、权限与接口目录")
class CatalogBusinessTest {
  private final Permission menu = Permission.restore(10L, 1L, null, "课程", "course:view", MENU, ACTIVE);
  private final Permission edit = Permission.restore(11L, 1L, 10L, "编辑", "course:edit", BUTTON, ACTIVE);
  private final Permission other = Permission.restore(20L, 2L, null, "成绩", "grade:view", MENU, ACTIVE);
  private final Api api = Api.restore(30L, 1L, "listCourses", GET, "/courses", Set.of(10L));

  private static void expectError(ErrorCode code, ThrowingCallable action) {
    assertThatThrownBy(action)
        .isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.errorCode()).isEqualTo(code));
  }

  @Test
  @DisplayName("BE-R7f-01、BE-R7f-02、BE-R7f-03、BE-R7f-04 应用无权限且无接口时才允许删除")
  void applicationReferences() {
    BusinessApplication app = BusinessApplication.restore(1L, "course", "课程", ACTIVE);
    expectError(ErrorCode.CONFLICT, () -> app.requireDeletable(true, false));
    expectError(ErrorCode.CONFLICT, () -> app.requireDeletable(false, true));
    expectError(ErrorCode.CONFLICT, () -> app.requireDeletable(true, true));
    app.requireDeletable(false, false);
  }

  @Test
  @DisplayName("BE-R8-07 登录权限只能登记为独立按钮")
  void standaloneLogin() {
    expectError(ErrorCode.CONFLICT, () -> Permission.create(1L, "登录", Permission.LOGIN_CODE, MENU, null));
    expectError(ErrorCode.CONFLICT, () -> Permission.create(1L, "登录", Permission.LOGIN_CODE, BUTTON, menu));
    Permission login = Permission.create(1L, "登录", Permission.LOGIN_CODE, BUTTON, null);
    assertThat(login.isButton()).isTrue();
    assertThat(login.getParentId()).isNull();
  }

  @Test
  @DisplayName("BE-R8-03、BE-R8-08 菜单不能嵌套，按钮不能指向自己、其他按钮或外部菜单")
  void menuOwnership() {
    Permission button = Permission.restore(12L, 1L, null, "下载", "course:download", BUTTON, ACTIVE);
    Permission second = Permission.restore(13L, 1L, null, "作业", "task:view", MENU, ACTIVE);
    expectError(ErrorCode.CONFLICT, () -> menu.update("改名", "course:new", BUTTON, null, true));
    assertThat(menu.getType()).isEqualTo(MENU);
    assertThat(menu.getName()).isEqualTo("课程");
    assertThat(menu.getCode()).isEqualTo("course:view");
    expectError(ErrorCode.CONFLICT, () -> menu.changeMenu(second));
    expectError(ErrorCode.CONFLICT, () -> edit.changeMenu(edit));
    expectError(ErrorCode.CONFLICT, () -> edit.changeMenu(button));
    expectError(ErrorCode.NOT_FOUND, () -> edit.changeMenu(other));
    assertThat(edit.getParentId()).isEqualTo(menu.getId());
    edit.changeMenu(null);
    assertThat(edit.getParentId()).isNull();
  }

  @Test
  @DisplayName("BE-R8-09 角色、接口、规则或下级按钮任一引用均阻止删除权限")
  void permissionReferences() {
    expectError(ErrorCode.CONFLICT, () -> menu.requireDeletable(true, false, false, false));
    expectError(ErrorCode.CONFLICT, () -> menu.requireDeletable(false, true, false, false));
    expectError(ErrorCode.CONFLICT, () -> menu.requireDeletable(false, false, true, false));
    expectError(ErrorCode.CONFLICT, () -> menu.requireDeletable(false, false, false, true));
    menu.requireDeletable(false, false, false, false);
  }

  @Test
  @DisplayName("BE-R9-01 标识和路由在应用内分别唯一，修改时排除当前接口")
  void uniqueOperationAndRoute() {
    List<Api> registered = List.of(api);
    expectError(ErrorCode.CONFLICT,
        () -> Api.register(1L, "listCourses", POST, "/other").requireUniqueAmong(registered));
    expectError(ErrorCode.CONFLICT,
        () -> Api.register(1L, "readCourses", GET, "/courses").requireUniqueAmong(registered));
    Api.register(1L, "createCourse", POST, "/courses").requireUniqueAmong(registered);
    Api.register(2L, "listCourses", GET, "/courses").requireUniqueAmong(registered);
    Api.restore(30L, 1L, "listCourses", GET, "/courses", Set.of()).requireUniqueAmong(registered);
  }

  @Test
  @DisplayName("BE-R9-02 解除一项关联保留其他权限，全部解绑后才能删除")
  void unlinkOnePermission() {
    assertThat(api.synchronizePermission(edit, Set.of(30L))).isTrue();
    assertThat(api.synchronizePermission(edit, Set.of(30L))).isFalse();
    assertThat(api.getPermissionIds()).containsExactlyInAnyOrder(10L, 11L);
    assertThat(api.allows(1L, Set.of(11L))).isTrue();
    assertThat(api.synchronizePermission(edit, Set.of())).isTrue();
    assertThat(api.allows(1L, Set.of(11L))).isFalse();
    assertThat(api.allows(1L, Set.of(10L))).isTrue();
    expectError(ErrorCode.CONFLICT, api::requireDeletable);
    api.configurePermissions(Set.of(), new PermissionCatalog(List.of(menu, edit), Set.of(1L)));
    assertThat(api.allows(1L, Set.of(10L, 11L))).isFalse();
    api.requireDeletable();
  }

  @Test
  @DisplayName("BE-R9-06 替换权限时拒绝跨应用或不存在的权限，保留原关联")
  void rejectForeignPermission() {
    PermissionCatalog catalog = new PermissionCatalog(List.of(menu, edit, other), Set.of(1L, 2L));
    expectError(ErrorCode.NOT_FOUND, () -> api.configurePermissions(Set.of(11L, 99L), catalog));
    assertThat(api.getPermissionIds()).containsExactly(10L);
    expectError(ErrorCode.CONFLICT, () -> api.configurePermissions(Set.of(11L, 20L), catalog));
    assertThat(api.getPermissionIds()).containsExactly(10L);
    api.configurePermissions(Set.of(11L), catalog);
    assertThat(api.getPermissionIds()).containsExactly(11L);
  }

  @Test
  @DisplayName("BE-R9-07 接口筛选须同时满足方法、权限和关键字")
  void filterApiList() {
    assertThat(api.matchesQuery(GET, 10L, "LIST")).isTrue();
    assertThat(api.matchesQuery(GET, 10L, "/COUR")).isTrue();
    assertThat(api.matchesQuery(POST, 10L, "list")).isFalse();
    assertThat(api.matchesQuery(GET, 11L, "list")).isFalse();
    assertThat(api.matchesQuery(GET, 10L, "grade")).isFalse();
    Api unlinked = Api.register(1L, "addCourse", POST, "/courses");
    assertThat(unlinked.matchesQuery(POST, null, null)).isTrue();
    assertThat(unlinked.matchesQuery(POST, 10L, null)).isFalse();
  }

  @Test
  @DisplayName("BE-R8-13 已有下属按钮的菜单和登录按钮拒绝非法修改，原字段保留")
  void rejectedPermissionUpdate() {
    expectError(ErrorCode.CONFLICT, () -> menu.update("新名称", "new", BUTTON, null, true));
    assertThat(menu.isMenu()).isTrue();
    assertThat(menu.getName()).isEqualTo("课程");
    assertThat(menu.getCode()).isEqualTo("course:view");
    expectError(ErrorCode.CONFLICT, () -> edit.update("登录", Permission.LOGIN_CODE, BUTTON, menu, false));
    assertThat(edit.getName()).isEqualTo("编辑");
    assertThat(edit.getCode()).isEqualTo("course:edit");
    assertThat(edit.getParentId()).isEqualTo(menu.getId());
    edit.update("登录", Permission.LOGIN_CODE, BUTTON, null, false);
    assertThat(edit.getParentId()).isNull();
    assertThat(edit.getCode()).isEqualTo(Permission.LOGIN_CODE);
  }
}
