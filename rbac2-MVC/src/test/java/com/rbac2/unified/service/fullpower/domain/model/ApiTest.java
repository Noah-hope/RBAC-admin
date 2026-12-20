package com.rbac2.unified.service.fullpower.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.rbac2.unified.service.fullpower.domain.collaboration.ApiDependencies;
import com.rbac2.unified.service.fullpower.domain.gateway.PermissionCatalogGateway;
import com.rbac2.unified.service.fullpower.domain.repository.ApiRepository;
import com.rbac2.unified.service.port.common.RequestMethod;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import com.rbac2.unified.service.port.permission.PermissionType;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("FullPower 接口配置")
class ApiTest {
  private final Api api = Api.register(10L, "listCourses", RequestMethod.GET, "/courses");
  private final PermissionCatalog catalog = new PermissionCatalog(List.of(
      Permission.restore(1L, 10L, null, "课程", "course:view", PermissionType.MENU, ResourceStatus.ACTIVE),
      Permission.restore(2L, 10L, 1L, "编辑", "course:edit", PermissionType.BUTTON, ResourceStatus.ACTIVE),
      Permission.restore(3L, 20L, null, "成绩", "grade:view", PermissionType.MENU, ResourceStatus.ACTIVE)),
      Set.of(10L, 20L));

  @Test
  @DisplayName("请求方法和关联权限须同时匹配，关键字忽略大小写匹配接口标识或路径")
  void matchesQuery() {
    assertThat(api.matchesQuery(null, null, null)).isTrue();
    assertThat(api.matchesQuery(null, 1L, null)).isFalse();
    api.configurePermissions(Set.of(1L, 2L), catalog);

    assertThat(api.matchesQuery(RequestMethod.GET, 1L, "LIST")).isTrue();
    assertThat(api.matchesQuery(null, 2L, "/COUR")).isTrue();
    assertThat(api.matchesQuery(RequestMethod.GET, null, "")).isTrue();
    assertThat(api.matchesQuery(RequestMethod.POST, 1L, "list")).isFalse();
    assertThat(api.matchesQuery(RequestMethod.GET, 3L, "list")).isFalse();
    assertThat(api.matchesQuery(RequestMethod.GET, 1L, "grades")).isFalse();
  }

  @Test
  @DisplayName("权限不存在优先于跨应用冲突，失败时保留原关联")
  void rejectInvalidPermissions() {
    api.configurePermissions(Set.of(1L), catalog);
    Set<Long> mixed = new LinkedHashSet<>(List.of(3L, 999L));
    rejected(() -> api.configurePermissions(mixed, catalog), ErrorCode.NOT_FOUND);
    rejected(() -> api.configurePermissions(Set.of(2L, 3L), catalog), ErrorCode.CONFLICT);
    assertThat(api.getPermissionIds()).containsExactly(1L);
  }

  @Test
  @DisplayName("从权限侧同步关联时只报告实际变化，保留接口的其他权限")
  void synchronizePermission() {
    Api current = Api.restore(7L, 10L, "listCourses", RequestMethod.GET, "/courses", Set.of(1L));
    Permission edit = catalog.require(2L);

    assertThat(current.synchronizePermission(edit, Set.of(8L))).isFalse();
    assertThat(current.synchronizePermission(edit, Set.of(7L, 8L))).isTrue();
    assertThat(current.getPermissionIds()).containsExactlyInAnyOrder(1L, 2L);
    assertThat(current.synchronizePermission(edit, Set.of(7L))).isFalse();
    assertThat(current.synchronizePermission(edit, Set.of())).isTrue();
    assertThat(current.getPermissionIds()).containsExactly(1L);
  }

  @Test
  @DisplayName("从权限侧同步时拒绝跨应用关联，原有权限保持不变")
  void rejectForeignPermission() {
    Api current = Api.restore(7L, 10L, "listCourses", RequestMethod.GET, "/courses", Set.of(1L));
    rejected(() -> current.synchronizePermission(catalog.require(3L), Set.of(7L)), ErrorCode.CONFLICT);
    assertThat(current.getPermissionIds()).containsExactly(1L);
  }

  @Test
  @DisplayName("同应用任一有效权限命中即可访问，解除全部关联后才可删除")
  void accessAndDeletion() {
    assertThat(api.allows(10L, Set.of(1L))).isFalse();
    api.configurePermissions(Set.of(1L, 2L), catalog);
    assertThat(api.allows(10L, Set.of(2L))).isTrue();
    assertThat(api.allows(10L, Set.of(3L))).isFalse();
    assertThat(api.allows(20L, Set.of(1L))).isFalse();
    rejected(api::requireDeletable, ErrorCode.CONFLICT);
    api.configurePermissions(Set.of(), catalog);
    assertThat(api.allows(10L, Set.of(2L))).isFalse();
    api.requireDeletable();
  }

  @Test
  @DisplayName("同应用内标识和路由各自唯一，允许不同方法使用相同路径或跨应用复用")
  void uniquenessWithinApplication() {
    Api sameOperation = Api.register(10L, "listCourses", RequestMethod.POST, "/other");
    Api sameRoute = Api.register(10L, "searchCourses", RequestMethod.GET, "/courses");
    rejected(() -> api.requireUniqueAmong(List.of(sameOperation)), ErrorCode.CONFLICT);
    rejected(() -> api.requireUniqueAmong(List.of(sameRoute)), ErrorCode.CONFLICT);
    api.requireUniqueAmong(List.of(
        Api.register(10L, "createCourse", RequestMethod.POST, "/courses"),
        Api.register(20L, "listCourses", RequestMethod.GET, "/courses")));
  }

  @Test
  @DisplayName("编辑时排除自身，仍需检查其他已登记接口")
  void excludeCurrentApi() {
    Api current = Api.restore(1L, 10L, "listCourses", RequestMethod.GET, "/courses", Set.of());
    List<Api> stored = List.of(
        Api.restore(1L, 10L, "listCourses", RequestMethod.GET, "/courses", Set.of()),
        Api.restore(2L, 10L, "createCourse", RequestMethod.POST, "/courses", Set.of()));
    current.requireUniqueAmong(stored);
    current.update("addCourse", RequestMethod.POST, "/courses");
    rejected(() -> current.requireUniqueAmong(stored), ErrorCode.CONFLICT);
  }

  @Test
  @DisplayName("接口保存前检查应用内标识，冲突时不写入仓储")
  void validateBeforeSave() {
    ApiRepository apis = mock(ApiRepository.class);
    ApiDependencies dependencies = new ApiDependencies(apis, mock(PermissionCatalogGateway.class));
    when(apis.findByApplicationId(10L)).thenReturn(List.of(
        Api.restore(1L, 10L, "listCourses", RequestMethod.GET, "/other", Set.of())));
    rejected(() -> api.attach(dependencies).saveWithPermissions(Set.of()), ErrorCode.CONFLICT);
    verify(apis, never()).save(org.mockito.ArgumentMatchers.any());
  }

  private void rejected(Runnable action, ErrorCode code) {
    assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,
        error -> assertThat(error.errorCode()).isEqualTo(code));
  }
}
