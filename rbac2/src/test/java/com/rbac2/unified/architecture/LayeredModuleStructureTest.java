package com.rbac2.unified.architecture;

import com.rbac2.unified.RbacUnifiedApplication;
import com.rbac2.unified.api.user.UserController;
import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.service.ddd.application.auth.DddSessionService;
import com.rbac2.unified.service.ddd.application.user.DddUserService;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.user.UserUseCase;
import com.rbac2.unified.service.structured.auth.StructuredSessionService;
import com.rbac2.unified.service.structured.user.StructuredUserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

/** 验证统一包名下的业务模块与技术分层结构。 */
class LayeredModuleStructureTest {

  /** auth 与 user 模块都由结构化和 DDD 实现接入各自用例契约。 */
  @Test
  @DisplayName("目标包名下的业务模块由结构化与 DDD 实现共同接入 UseCase")
  void businessModulesHaveTwoImplementations() throws ClassNotFoundException {
    Class<?> application = Class.forName("com.rbac2.unified.RbacUnifiedApplication");
    Class<?> sessionUseCase = Class.forName("com.rbac2.unified.service.port.auth.SessionUseCase");
    Class<?> structuredSession = Class.forName(
        "com.rbac2.unified.service.structured.auth.StructuredSessionService");
    Class<?> dddSession = Class.forName("com.rbac2.unified.service.ddd.application.auth.DddSessionService");
    Class<?> userUseCase = Class.forName("com.rbac2.unified.service.port.user.UserUseCase");
    Class<?> structuredUser = Class.forName(
        "com.rbac2.unified.service.structured.user.StructuredUserService");
    Class<?> dddUser = Class.forName("com.rbac2.unified.service.ddd.application.user.DddUserService");
    Class<?> userController = Class.forName("com.rbac2.unified.api.user.UserController");
    Class<?> userEntity = Class.forName("com.rbac2.unified.infrastructure.persistence.entity.UserAccount");

    assertThat(application.getPackageName()).isEqualTo("com.rbac2.unified");
    assertThat(structuredSession).isAssignableTo(sessionUseCase);
    assertThat(dddSession).isAssignableTo(sessionUseCase);
    assertThat(structuredUser).isAssignableTo(userUseCase);
    assertThat(dddUser).isAssignableTo(userUseCase);
    assertThat(userController.getPackageName()).isEqualTo("com.rbac2.unified.api.user");
    assertThat(userEntity.getPackageName())
        .isEqualTo("com.rbac2.unified.infrastructure.persistence.entity");
  }
}
