package com.rbac2.unified.service.structured.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.rbac2.unified.service.port.api.ApiUseCase;
import com.rbac2.unified.service.port.api.command.ConfigureApiCommand;
import com.rbac2.unified.service.port.api.query.ListApisQuery;
import com.rbac2.unified.service.port.api.result.ApiResult;
import com.rbac2.unified.service.port.common.Authorization;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.common.RequestMethod;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** 使用真实仓储验证接口登记、应用隔离和权限关联。 */
@DataJpaTest(showSql = false, properties = {
    "spring.flyway.enabled=false", "spring.test.database.replace=none",
    "spring.datasource.url=jdbc:h2:mem:structuredApis;MODE=MySQL",
    "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
@Import(StructuredApiService.class)
class StructuredApiServiceTest {
  @Autowired
  private ApiUseCase apis;
  @Autowired
  private JdbcTemplate jdbc;
  @MockitoBean
  private Authorization authorization;

  @BeforeEach
  void prepare() {
    when(authorization.canAccessApi(anyString())).thenReturn(true);
    jdbc.update("""
        insert into sys_application(id, code, name, status) values
        (1, 'course', '课程', 'ACTIVE'), (2, 'grade', '成绩', 'ACTIVE')
        """);
    jdbc.update("""
        insert into sys_permission(id, application_id, code, name, type, status) values
        (1, 1, 'view', '查看', 'MENU', 'ACTIVE'), (2, 1, 'edit', '编辑', 'BUTTON', 'ACTIVE'),
        (3, 2, 'view', '查看', 'MENU', 'ACTIVE'), (4, 1, 'export', '导出', 'BUTTON', 'ACTIVE')
        """);
  }

  @Test
  @DisplayName("同应用内标识和路由分别唯一，不同方法可共用路径，不同应用可复用标识和路由")
  void enforceUniquenessWithinApplication() {
    apis.createApi(1L, read());
    apis.createApi(2L, read());
    ApiResult other = apis.createApi(1L,
        new ConfigureApiCommand("create", RequestMethod.POST, "/courses", List.of()));
    ConfigureApiCommand duplicateId = new ConfigureApiCommand("read", RequestMethod.GET, "/other", List.of());
    ConfigureApiCommand duplicateRoute = new ConfigureApiCommand("list", RequestMethod.GET, "/courses", List.of());
    assertError(ErrorCode.CONFLICT, () -> apis.createApi(1L, duplicateId));
    assertError(ErrorCode.CONFLICT, () -> apis.createApi(1L, duplicateRoute));
    assertError(ErrorCode.CONFLICT, () -> apis.updateApi(1L, other.id(), duplicateId));
    assertError(ErrorCode.CONFLICT, () -> apis.updateApi(1L, other.id(), duplicateRoute));
    assertThat(apis.getApi(1L, other.id())).isEqualTo(other);
  }

  @Test
  @DisplayName("修改时可保留自身标识和路由，关联权限按提交的完整集合替换")
  void replacePermissions() {
    Long apiId = apis.createApi(1L, read(1L, 2L)).id();
    ApiResult updated = apis.updateApi(1L, apiId, read(4L, 2L));
    assertThat(updated.permissionIds()).containsExactly(2L, 4L);
    assertThat(apis.getApi(1L, apiId)).isEqualTo(updated);
    assertError(ErrorCode.CONFLICT, () -> apis.deleteApi(1L, apiId));
    assertThat(apis.getApi(1L, apiId)).isEqualTo(updated);
    apis.updateApi(1L, apiId, read());
    assertThat(apis.getApi(1L, apiId).permissionIds()).isEmpty();
    apis.deleteApi(1L, apiId);
    assertError(ErrorCode.NOT_FOUND, () -> apis.getApi(1L, apiId));
  }

  @Test
  @DisplayName("拒绝不存在或跨应用的权限，保留接口原有配置")
  void rejectInvalidPermissions() {
    assertError(ErrorCode.NOT_FOUND, () -> apis.createApi(1L, read(999L)));
    assertError(ErrorCode.CONFLICT, () -> apis.createApi(1L, read(3L)));
    ApiResult original = apis.createApi(1L, read(1L));
    ConfigureApiCommand invalid = new ConfigureApiCommand("edit", RequestMethod.PUT, "/edit", List.of(2L, 3L));
    assertError(ErrorCode.CONFLICT, () -> apis.updateApi(1L, original.id(), invalid));
    assertThat(apis.getApi(1L, original.id())).isEqualTo(original);
  }

  @Test
  @DisplayName("应用不存在或接口不属于指定应用时返回资源不存在")
  void requireApplicationAndApi() {
    ApiResult original = apis.createApi(1L, read());
    assertError(ErrorCode.NOT_FOUND, () -> apis.createApi(999L, read()));
    assertError(ErrorCode.NOT_FOUND, () -> apis.getApi(2L, original.id()));
    assertError(ErrorCode.NOT_FOUND, () -> apis.updateApi(2L, original.id(), read(3L)));
    assertError(ErrorCode.NOT_FOUND, () -> apis.deleteApi(2L, original.id()));
    assertThat(apis.getApi(1L, original.id())).isEqualTo(original);
  }

  @Test
  @DisplayName("按应用、关键字、权限和请求方法筛选后分页，保留全部关联权限")
  void filterBeforePaging() {
    apis.createApi(1L, read(2L));
    apis.createApi(1L, new ConfigureApiCommand("add", RequestMethod.POST, "/courses", List.of(1L)));
    apis.createApi(1L, new ConfigureApiCommand("other", RequestMethod.GET, "/other", List.of(1L)));
    apis.createApi(1L, new ConfigureApiCommand("listCourses", RequestMethod.GET, "/list", List.of(1L)));
    ApiResult last = apis.createApi(1L,
        new ConfigureApiCommand("detail", RequestMethod.GET, "/courses/{id}", List.of(1L, 2L)));
    apis.createApi(2L, read(3L));
    PageResult<ApiResult> page = apis.listApis(1L, new ListApisQuery("COURSES", 1L, RequestMethod.GET, 2, 1));
    assertThat(page.total()).isEqualTo(2);
    assertThat(page.items()).containsExactly(last);
    assertThat(apis.listApis(2L, new ListApisQuery(null, null, null, 1, 20)).total()).isOne();
  }

  @Test
  @DisplayName("无权执行接口增删改查时拒绝访问，原数据不变")
  void denyUnauthorizedOperations() {
    ApiResult original = apis.createApi(1L, read());
    ListApisQuery query = new ListApisQuery(null, null, null, 1, 20);
    when(authorization.canAccessApi(anyString())).thenReturn(false);
    assertError(ErrorCode.FORBIDDEN, () -> apis.listApis(1L, query));
    assertError(ErrorCode.FORBIDDEN, () -> apis.getApi(1L, original.id()));
    assertError(ErrorCode.FORBIDDEN, () -> apis.createApi(2L, read()));
    assertError(ErrorCode.FORBIDDEN, () -> apis.updateApi(1L, original.id(), read(1L)));
    assertError(ErrorCode.FORBIDDEN, () -> apis.deleteApi(1L, original.id()));
    when(authorization.canAccessApi("listApis")).thenReturn(true);
    assertThat(apis.listApis(1L, query).items()).containsExactly(original);
    assertThat(apis.listApis(2L, query).items()).isEmpty();
  }

  private ConfigureApiCommand read(Long... permissionIds) {
    return new ConfigureApiCommand("read", RequestMethod.GET, "/courses", List.of(permissionIds));
  }

  private void assertError(ErrorCode expected, ThrowingCallable operation) {
    assertThatThrownBy(operation)
        .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(expected));
  }
}
