package com.rbac2.unified.api.app;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.rbac2.unified.service.port.app.ApplicationUseCase;
import com.rbac2.unified.service.port.app.command.CreateApplicationCommand;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** 接入应用 HTTP 契约。 */
@WebMvcTest(ApplicationController.class)
class ApplicationControllerTest {
  private static final String URL = "/api/v1/applications";
  private static final ApplicationResult APP =
      new ApplicationResult(1L, ResourceStatus.ACTIVE, "课程", "course");

  @Autowired
  MockMvc mvc;

  @MockitoBean
  ApplicationUseCase apps;

  @Test
  @DisplayName("应用列表直接返回数组，详情返回应用编码")
  void read() throws Exception {
    when(apps.listApplications()).thenReturn(List.of(APP));
    when(apps.getApplication(1L)).thenReturn(APP);
    mvc.perform(get(URL)).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(1));
    mvc.perform(get(URL + "/1")).andExpect(status().isOk()).andExpect(jsonPath("$.code").value("course"));
  }

  @Test
  @DisplayName("登记、改名、停用和删除应用")
  void write() throws Exception {
    when(apps.createApplication(new CreateApplicationCommand("课程", "course"))).thenReturn(APP);
    when(apps.updateApplication(1L, "教学")).thenReturn(
        new ApplicationResult(1L, ResourceStatus.ACTIVE, "教学", "course"));
    when(apps.changeApplicationStatus(1L, ResourceStatus.DISABLED)).thenReturn(
        new ApplicationResult(1L, ResourceStatus.DISABLED, "教学", "course"));
    mvc.perform(post(URL).contentType("application/json").content("{\"name\":\"课程\",\"code\":\"course\"}"))
        .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(1));
    mvc.perform(put(URL + "/1").contentType("application/json").content("{\"name\":\"教学\"}"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("教学"));
    mvc.perform(patch(URL + "/1/status").contentType("application/json").content("{\"status\":\"DISABLED\"}"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DISABLED"));
    mvc.perform(delete(URL + "/1")).andExpect(status().isNoContent()).andExpect(content().string(""));
    verify(apps).deleteApplication(1L);
  }

  @Test
  @DisplayName("无效编号、编码和改名时提交编码均在 HTTP 边界拒绝")
  void invalid() throws Exception {
    mvc.perform(get(URL + "/0")).andExpect(status().isBadRequest());
    mvc.perform(post(URL).contentType("application/json").content("{\"name\":\"课程\",\"code\":\"A\"}"))
        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    mvc.perform(put(URL + "/1").contentType("application/json").content("{\"name\":\"课程\",\"code\":\"new\"}"))
        .andExpect(status().isBadRequest());
    verifyNoInteractions(apps);
  }

  @Test
  @DisplayName("区分未认证、无权限、业务冲突及约束违规")
  void businessErrors() throws Exception {
    when(apps.getApplication(1L))
        .thenThrow(BusinessException.unauthenticated("会话过期"))
        .thenThrow(BusinessException.forbidden("无权查看"));
    mvc.perform(get(URL + "/1")).andExpect(status().isUnauthorized());
    mvc.perform(get(URL + "/1")).andExpect(status().isForbidden());
    doThrow(BusinessException.conflict("仍有权限"))
        .doThrow(BusinessException.constraintViolation("违反约束", List.of(
            new BusinessException.ConstraintViolation(7L, "互斥", "冲突"))))
        .when(apps).deleteApplication(1L);
    mvc.perform(delete(URL + "/1")).andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONFLICT"));
    mvc.perform(delete(URL + "/1")).andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONSTRAINT_VIOLATION"))
        .andExpect(jsonPath("$.violations[0].ruleId").value(7));
  }

  @Test
  @DisplayName("资源不存在返回标准问题响应，内部错误隐藏技术细节")
  void errors() throws Exception {
    when(apps.getApplication(1L)).thenThrow(BusinessException.notFound("应用不存在"));
    mvc.perform(get(URL + "/1")).andExpect(status().isNotFound())
        .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
        .andExpect(jsonPath("$.code").value("NOT_FOUND")).andExpect(jsonPath("$.violations").isEmpty());
    when(apps.getApplication(2L)).thenThrow(new IllegalStateException("secret"));
    mvc.perform(get(URL + "/2")).andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.detail").value("服务内部错误"));
  }
}
