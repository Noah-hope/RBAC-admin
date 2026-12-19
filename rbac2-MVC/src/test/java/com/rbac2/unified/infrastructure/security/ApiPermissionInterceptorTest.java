package com.rbac2.unified.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rbac2.unified.api.shared.security.ApiPermission;
import com.rbac2.unified.service.port.api.ApiUseCase;
import com.rbac2.unified.service.port.app.ApplicationUseCase;
import com.rbac2.unified.service.port.auth.IdentityDirectoryUseCase;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.auth.result.AuthenticatedSessionResult;
import com.rbac2.unified.service.port.constraint.ConstraintUseCase;
import com.rbac2.unified.service.port.department.DepartmentUseCase;
import com.rbac2.unified.service.port.department.command.ConfigureDepartmentCommand;
import com.rbac2.unified.service.port.department.result.DepartmentResult;
import com.rbac2.unified.service.port.permission.PermissionUseCase;
import com.rbac2.unified.service.port.role.RoleUseCase;
import com.rbac2.unified.service.port.user.UserUseCase;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** 按 MVC 的实际路由检查鉴权覆盖和执行顺序。 */
@WebMvcTest
@Import({SessionAuthentication.class, ApiPermissionInterceptor.class, ApiPermissionWebConfiguration.class})
@MockitoBean(types = {ApiUseCase.class, ApplicationUseCase.class, IdentityDirectoryUseCase.class,
    ConstraintUseCase.class, PermissionUseCase.class, RoleUseCase.class, UserUseCase.class})
class ApiPermissionInterceptorTest {

  private static final Set<String> WITHOUT_OPERATION_CHECK = Set.of(
      "login", "logout", "getIdentityCurrentUser", "checkIdentityPermission",
      "listApiAuthorities", "getApiAuthority", "getMyAuthorization", "previewMyAccess");

  @Autowired
  private MockMvc mvc;
  @Autowired
  private RequestMappingHandlerMapping mappings;
  @MockitoBean
  private SessionUseCase sessions;
  @MockitoBean
  private PermissionCheckUseCase checks;
  @MockitoBean
  private DepartmentUseCase departments;

  @Test
  @DisplayName("逐一核对受保护的实际路由，拒绝时只检查本次操作且不执行用例")
  void protectedOperations() throws Exception {
    when(sessions.authenticate("test")).thenReturn(new AuthenticatedSessionResult(1L, "permission-center"));
    Set<String> exempt = new HashSet<>();
    Set<String> protectedIds = new HashSet<>();
    for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : mappings.getHandlerMethods().entrySet()) {
      HandlerMethod handler = entry.getValue();
      if (!handler.getBeanType().getPackageName().startsWith("com.rbac2.unified.api.")) {
        continue;
      }
      String operation = handler.getMethod().getName();
      ApiPermission permission = handler.getMethodAnnotation(ApiPermission.class);
      if (WITHOUT_OPERATION_CHECK.contains(operation)) {
        assertThat(permission).as(operation).isNull();
        exempt.add(operation);
        continue;
      }
      assertThat(permission).as(operation).isNotNull();
      assertThat(permission.value()).isEqualTo(operation);
      assertThat(protectedIds.add(operation)).as(operation).isTrue();
      RequestMappingInfo mapping = entry.getKey();
      HttpMethod method = HttpMethod.valueOf(mapping.getMethodsCondition().getMethods().iterator().next().name());
      String path = mapping.getPatternValues().iterator().next().replaceAll("[{][^}]+[}]", "1");
      mvc.perform(request(method, path).header("Authorization", "Bearer test"))
          .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
      verify(checks).getApiAuthority(operation);
    }
    assertThat(exempt).isEqualTo(WITHOUT_OPERATION_CHECK);
    assertThat(protectedIds).hasSize(47);
    verifyNoMoreInteractions(checks);
    verifyNoInteractions(departments);
  }

  @Test
  @DisplayName("未认证和登录其他应用的请求在操作鉴权前被拒绝")
  void authenticationFirst() throws Exception {
    when(sessions.authenticate("course")).thenReturn(new AuthenticatedSessionResult(1L, "course"));
    mvc.perform(get("/api/v1/departments")).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/v1/departments").header("Authorization", "Bearer course"))
        .andExpect(status().isForbidden());
    verifyNoInteractions(checks, departments);
  }

  @Test
  @DisplayName("仅有修改权限即可更新，详情查询仍被拒绝")
  void writeWithoutRead() throws Exception {
    when(sessions.authenticate("editor")).thenReturn(new AuthenticatedSessionResult(1L, "permission-center"));
    when(checks.getApiAuthority("updateDepartment")).thenReturn(true);
    ConfigureDepartmentCommand command = new ConfigureDepartmentCommand("新系", 1L);
    when(departments.updateDepartment(2L, command)).thenReturn(new DepartmentResult(2L, "新系", 1L));

    mvc.perform(put("/api/v1/departments/2").header("Authorization", "Bearer editor")
            .contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"新系","parentId":1}
                """))
        .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("新系"));
    mvc.perform(get("/api/v1/departments/2").header("Authorization", "Bearer editor"))
        .andExpect(status().isForbidden());
    verify(checks).getApiAuthority("updateDepartment");
    verify(checks).getApiAuthority("getDepartment");
    verify(departments).updateDepartment(2L, command);
    verifyNoMoreInteractions(checks, departments);
  }
}
