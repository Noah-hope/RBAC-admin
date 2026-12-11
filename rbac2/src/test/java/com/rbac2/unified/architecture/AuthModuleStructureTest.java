package com.rbac2.unified.architecture;

import com.rbac2.unified.service.ddd.auth.DddSessionService;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.auth.command.SignInCommand;
import com.rbac2.unified.service.port.auth.result.LoginResult;
import com.rbac2.unified.service.structured.auth.StructuredSessionService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

/** 登录契约供结构化和 DDD 实现共同使用。 */
class AuthModuleStructureTest {

  /** 登录接收业务命令并返回业务结果，HTTP 映射在控制器内完成。 */
  @Test
  @DisplayName("UC-01 两种实现共用登录命令和结果")
  void bothImplementationsUseTheSignInContract() throws NoSuchMethodException {
    assertThat(StructuredSessionService.class).isAssignableTo(SessionUseCase.class);
    assertThat(DddSessionService.class).isAssignableTo(SessionUseCase.class);
    assertThat(SessionUseCase.class.getMethod("login", SignInCommand.class, String.class)
        .getReturnType()).isEqualTo(LoginResult.class);
  }
}
