package com.rbac2.unified.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.rbac2.unified.service.port.api.ApiUseCase;
import com.rbac2.unified.service.port.api.query.ListApisQuery;
import com.rbac2.unified.service.port.app.ApplicationUseCase;
import com.rbac2.unified.service.port.auth.IdentityDirectoryUseCase;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.common.RequestMethod;
import com.rbac2.unified.service.port.constraint.ConstraintUseCase;
import com.rbac2.unified.service.port.department.DepartmentUseCase;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.permission.PermissionUseCase;
import com.rbac2.unified.service.port.role.RoleUseCase;
import com.rbac2.unified.service.port.user.UserUseCase;
import com.rbac2.unified.service.port.user.command.UpdateUserCommand;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** 跨模块 HTTP 契约与特殊请求边界。 */
@WebMvcTest
class ApiBoundaryTest {
  @Autowired
  MockMvc mvc;

  @MockitoBean
  ApiUseCase api;

  @MockitoBean
  ApplicationUseCase application;

  @MockitoBean
  IdentityDirectoryUseCase identitydirectory;

  @MockitoBean
  PermissionCheckUseCase permissioncheck;

  @MockitoBean
  SessionUseCase session;

  @MockitoBean
  ConstraintUseCase constraint;

  @MockitoBean
  DepartmentUseCase department;

  @MockitoBean
  PermissionUseCase permission;

  @MockitoBean
  RoleUseCase role;

  @MockitoBean
  UserUseCase user;

  @ParameterizedTest
  @ValueSource(strings = {"Bearer test-token", "Bearer    test-token  ", "bearer  test-token "})
  @DisplayName("退出时仅将去除首尾空白的令牌传给会话用例")
  void logoutTrimsToken(String authorization) throws Exception {
    mvc.perform(post("/auth/logout").header("Authorization", authorization))
        .andExpect(status().isNoContent());
    verify(session).logout("test-token");
  }

  @ParameterizedTest
  @ValueSource(strings = {"Bearer ", "Bearer    ", "Basic test-token"})
  @DisplayName("空白令牌或错误认证方式不能注销会话")
  void logoutRejectsInvalidToken(String authorization) throws Exception {
    mvc.perform(post("/auth/logout").header("Authorization", authorization))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    verifyNoInteractions(session);
  }

  @ParameterizedTest
  @ValueSource(strings = {"applications/1", "users/1", "roles/1", "constraints/1",
      "applications/1/permissions/2"})
  @DisplayName("五个启停接口统一拒绝缺失状态和未知状态")
  void invalidStatus(String resource) throws Exception {
    for (String body : new String[]{"{}", "{\"status\":\"UNKNOWN\"}"}) {
      mvc.perform(patch("/api/v1/" + resource + "/status").contentType("application/json").content(body))
          .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }
    verifyNoInteractions(application, user, role, constraint, permission);
  }

  @Test
  @DisplayName("登录拒绝多个应用，约束拒绝重复的互斥成员")
  void invalidPayloads() throws Exception {
    mvc.perform(post("/auth/login").contentType("application/json").content("""
        {"username":"test","password":"pw","systems":["a","b"]}
        """)).andExpect(status().isBadRequest());
    mvc.perform(post("/api/v1/constraints").contentType("application/json").content("""
        {"name":"互斥","targetType":"UR","kind":"MUTEX","memberIds":[1,1]}
        """)).andExpect(status().isBadRequest());
    verifyNoInteractions(session, constraint);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", ",\"phone\":null", ",\"phone\":\"\"", ",\"phone\":\"   \"",
      ",\"phone\":\"1234567890123456789012345\""})
  @DisplayName("新增和修改用户均拒绝缺失、空白或超过 24 个字符的手机号")
  void invalidPhone(String field) throws Exception {
    String body = """
        {"username":"test","name":"张三","departmentId":2%s%s}
        """;
    mvc.perform(post("/api/v1/users").contentType("application/json")
            .content(body.formatted(field, ",\"initialPassword\":\"example123\"")))
        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    mvc.perform(put("/api/v1/users/1").contentType("application/json")
            .content(body.formatted(field, "")))
        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    verifyNoInteractions(user);
  }

  @Test
  @DisplayName("修改用户时直接传递必填手机号")
  void updatePhone() throws Exception {
    UpdateUserCommand command = new UpdateUserCommand("test", "张三", "13800000000", 2L);
    when(user.updateUser(1L, command)).thenThrow(BusinessException.notFound("用户不存在"));
    mvc.perform(put("/api/v1/users/1").contentType("application/json").content("""
        {"username":"test","name":"张三","departmentId":2,"phone":"13800000000"}
        """)).andExpect(status().isNotFound());
    verify(user).updateUser(1L, command);
  }

  @Test
  @DisplayName("校验失败提示字段和限制，类型转换失败不回显提交值")
  void parameterDetails() throws Exception {
    mvc.perform(post("/api/v1/users").contentType("application/json").content("""
        {"username":"test","name":"张三","departmentId":2,"initialPassword":"example123"}
        """)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("手机号不能为空"));
    mvc.perform(get("/api/v1/users").param("page", "0")).andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.detail").value("page 必须大于 0"));
    mvc.perform(get("/api/v1/users/sensitive-value")).andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.detail").value("userId 类型不正确"));
    mvc.perform(get("/api/v1/me/application-access")).andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.detail").value("缺少参数 applicationCode"));
    mvc.perform(post("/auth/login").contentType("application/json").content("{"))
        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("请求体格式不正确"));
  }

  @Test
  @DisplayName("协议错误保留允许的方法和媒体类型，使用统一错误结构")
  void protocolErrors() throws Exception {
    mvc.perform(put("/api/v1/applications")).andExpect(status().isMethodNotAllowed())
        .andExpect(header().string("Allow", containsString("GET")))
        .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
        .andExpect(jsonPath("$.status").value(405)).andExpect(jsonPath("$.code").value("INVALID_INPUT"))
        .andExpect(jsonPath("$.violations").isEmpty());
    mvc.perform(post("/api/v1/applications").contentType("text/plain").content("example"))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(header().string("Accept", containsString("application/json")))
        .andExpect(jsonPath("$.status").value(415)).andExpect(jsonPath("$.code").value("INVALID_INPUT"))
        .andExpect(jsonPath("$.violations").isEmpty());
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  @DisplayName("内部故障记录异常类型和堆栈，响应和日志都隐藏原始消息")
  void safeServerError(CapturedOutput output) throws Exception {
    when(application.getApplication(1L)).thenThrow(
        new IllegalStateException("private-message", new RuntimeException("private-cause")));
    mvc.perform(get("/api/v1/applications/1")).andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.detail").value("服务内部错误"));
    assertThat(output.getAll()).contains("IllegalStateException", "ApiBoundaryTest.safeServerError")
        .doesNotContain("private-message", "private-cause");
  }

  @Test
  @DisplayName("接口分页查询传递所属应用、筛选条件和默认分页值")
  void apiQuery() throws Exception {
    ListApisQuery query = new ListApisQuery("course", 2L, RequestMethod.GET, 1L, 20);
    when(api.listApis(1L, query)).thenReturn(new PageResult<>(1L, 20, 0L, List.of()));
    mvc.perform(get("/api/v1/applications/1/apis").param("keyword", "course")
            .param("permissionId", "2").param("httpMethod", "GET"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());
    verify(api).listApis(1L, query);
  }

  @ParameterizedTest
  @ValueSource(strings = {"CV", "application:login", "course.v1_read-2"})
  @DisplayName("鉴权路径保留接入应用提供的标识")
  void validIdentifiers(String identifier) throws Exception {
    mvc.perform(get("/auth/permissions/{permission}", identifier)).andExpect(status().isOk());
    mvc.perform(get("/auth/api-permissions/{operationId}", identifier))
        .andExpect(status().isOk()).andExpect(jsonPath("$.operationId").value(identifier));
    verify(permissioncheck).checkIdentityPermission(identifier);
    verify(permissioncheck).getApiAuthority(identifier);
  }

  @ParameterizedTest
  @ValueSource(strings = {"a/b", "a?b", "a#b", "a b", ".", "..", "a%2Fb"})
  @DisplayName("登记权限、登记接口和访问预览拒绝不可用的路径标识")
  void invalidIdentifiers(String identifier) throws Exception {
    mvc.perform(post("/api/v1/applications/1/apis").contentType("application/json").content("""
        {"operationId":"%s","httpMethod":"GET","path":"/courses","permissionIds":[]}
        """.formatted(identifier))).andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.detail").value("接口标识格式不正确"));
    mvc.perform(post("/api/v1/applications/1/permissions").contentType("application/json").content("""
        {"name":"课程","code":"%s","type":"MENU","parentId":null,"apiIds":[]}
        """.formatted(identifier))).andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.detail").value("权限标识格式不正确"));
    mvc.perform(get("/api/v1/me/application-access").param("applicationCode", "course")
            .param("operationId", identifier)).andExpect(status().isBadRequest());
    verifyNoInteractions(api, permission, user);
  }
}
