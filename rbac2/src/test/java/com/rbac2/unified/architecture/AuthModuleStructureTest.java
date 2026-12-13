package com.rbac2.unified.architecture;

import com.rbac2.unified.service.ddd.application.auth.DddSessionService;
import com.rbac2.unified.service.fullpower.application.auth.FullPowerSessionService;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.auth.command.SignInCommand;
import com.rbac2.unified.service.port.auth.query.ApplicationAccessQuery;
import com.rbac2.unified.service.port.auth.result.LoginResult;
import com.rbac2.unified.service.structured.auth.StructuredSessionService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

/** 检查认证模块在三种实现中使用同一份用例契约。 */
class AuthModuleStructureTest {

  /** 登录接收业务命令并返回业务结果，HTTP 映射在控制器内完成。 */
  @Test
  @DisplayName("UC-01 三种实现共用登录命令和结果")
  void implementationsUseTheSignInContract() throws NoSuchMethodException {
    assertThat(StructuredSessionService.class).isAssignableTo(SessionUseCase.class);
    assertThat(DddSessionService.class).isAssignableTo(SessionUseCase.class);
    assertThat(FullPowerSessionService.class).isAssignableTo(SessionUseCase.class);
    assertThat(SessionUseCase.class.getMethod("login", SignInCommand.class, String.class)
        .getReturnType()).isEqualTo(LoginResult.class);
  }

  /** 会话认证和应用访问预览返回认证模块中的结果类型。 */
  @Test
  void authUseCasesReturnAuthResults() throws NoSuchMethodException {
    String results = "com.rbac2.unified.service.port.auth.result";
    assertThat(SessionUseCase.class.getMethod("authenticate", String.class).getReturnType().getPackageName())
        .isEqualTo(results);
    assertThat(PermissionCheckUseCase.class.getMethod("applicationAccess", long.class, ApplicationAccessQuery.class)
        .getReturnType().getPackageName()).isEqualTo(results);
  }
}
