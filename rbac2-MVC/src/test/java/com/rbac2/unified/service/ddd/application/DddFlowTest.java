package com.rbac2.unified.service.ddd.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbac2.unified.service.port.ServiceFlowContract;
import com.rbac2.unified.service.port.api.ApiUseCase;
import com.rbac2.unified.service.port.app.ApplicationUseCase;
import com.rbac2.unified.service.port.constraint.ConstraintUseCase;
import com.rbac2.unified.service.port.department.DepartmentUseCase;
import com.rbac2.unified.service.port.auth.IdentityDirectoryUseCase;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.permission.PermissionUseCase;
import com.rbac2.unified.service.port.role.RoleUseCase;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.user.UserUseCase;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.TestPropertySource;

/** 验证 ddd 策略下的用例协作。 */
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:dddFlow;MODE=MySQL",
    "app.backend-strategy=ddd"
})
class DddFlowTest extends ServiceFlowContract {

  @Test
  @DisplayName("选择 DDD 后每个用例端口只有一个实现，全部来自 DDD 应用层")
  void strategy(
      @Autowired
      ApplicationContext context) {
    List<Class<?>> ports = List.of(ApiUseCase.class, ApplicationUseCase.class, ConstraintUseCase.class,
        DepartmentUseCase.class, IdentityDirectoryUseCase.class, PermissionCheckUseCase.class,
        PermissionUseCase.class, RoleUseCase.class, SessionUseCase.class, UserUseCase.class);
    for (Class<?> port : ports) {
      assertThat(context.getBeansOfType(port).values()).as(port.getSimpleName()).singleElement()
          .satisfies(bean -> assertThat(AopUtils.getTargetClass(bean).getPackageName())
              .startsWith("com.rbac2.unified.service.ddd.application."));
    }
  }
}
