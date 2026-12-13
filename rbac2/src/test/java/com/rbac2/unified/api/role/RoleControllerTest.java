package com.rbac2.unified.api.role;

import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.port.role.result.RoleDetailsResult;
import com.rbac2.unified.service.port.audit.OperationLogUseCase;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.auth.result.AuthenticatedSessionResult;
import com.rbac2.unified.service.port.role.RoleUseCase;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 隔离验证共享角色接口的 HTTP 绑定、验证和分派，不填入任何业务实现。 */
@WebMvcTest(RoleController.class)
class RoleControllerTest {
  private static final String ROLE_URL = "/api/v1/roles/{roleId}";
  private static final SessionUser ACTOR = new SessionUser(1L, "admin", "管理员", null, "TOTAL_ADMIN");

  @Autowired
  private MockMvc mvc;

  @MockitoBean
  private RoleUseCase roles;

  @MockitoBean
  private SessionUseCase sessions;

  @MockitoBean
  private PermissionCheckUseCase permissions;

  @MockitoBean
  private OperationLogUseCase logs;

  /** 为请求提供已认证的操作人。 */
  @BeforeEach
  void authenticate() {
    given(sessions.authenticate("test-token"))
        .willReturn(new AuthenticatedSessionResult(ACTOR, List.of()));
  }

  /** 合法请求应调用共用服务接口，并序列化服务返回的结果。 */
  @Test
  @DisplayName("角色配置 HTTP 契约：合法请求分派给共用 Service 接口")
  void delegatesValidUpdate() throws Exception {
    given(roles.update(eq(ACTOR), eq(42L), any(ConfigureRoleCommand.class)))
        .willReturn(new RoleDetailsResult(42, "测试角色", "", List.of(), "BUSINESS", List.of(),
            List.of(), 0, 0, List.of(), List.of(), 0));
    mvc.perform(update("""
            {"name":"测试角色","permissionIds":[],"inheritedRoleIds":[]}
            """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(42));
  }

  /** 缺少父角色列表在 HTTP 边界拒绝，不调用角色业务服务。 */
  @Test
  @DisplayName("角色配置 HTTP 契约：缺少父角色列表返回 400")
  void rejectsMissingParentsBeforeService() throws Exception {
    mvc.perform(update("""
            {"name":"测试角色","permissionIds":[]}
            """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    verifyNoInteractions(roles);
  }

  private MockHttpServletRequestBuilder update(String json) {
    return put(ROLE_URL, 42L)
        .header(HttpHeaders.AUTHORIZATION, "Bearer test-token")
        .contentType(MediaType.APPLICATION_JSON)
        .content(json);
  }
}
