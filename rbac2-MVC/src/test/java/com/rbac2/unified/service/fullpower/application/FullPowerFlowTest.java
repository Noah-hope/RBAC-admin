package com.rbac2.unified.service.fullpower.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbac2.unified.service.port.ServiceFlowContract;
import com.rbac2.unified.service.port.api.ApiUseCase;
import com.rbac2.unified.service.port.app.ApplicationUseCase;
import com.rbac2.unified.service.port.auth.IdentityDirectoryUseCase;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.constraint.ConstraintUseCase;
import com.rbac2.unified.service.port.department.DepartmentUseCase;
import com.rbac2.unified.service.port.permission.PermissionUseCase;
import com.rbac2.unified.service.port.role.RoleUseCase;
import com.rbac2.unified.service.port.user.UserUseCase;
import java.lang.reflect.Field;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.TestPropertySource;

/** 验证 fullpower 策略下的用例协作。 */
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:fullpowerFlow;MODE=MySQL",
    "app.backend-strategy=fullpower"
})
class FullPowerFlowTest extends ServiceFlowContract {

  @Test
  @DisplayName("每个用例仅由一个 FullPower 应用服务实现，加载和装配交给目录")
  void strategy(
      @Autowired
      ApplicationContext context) {
    List<Class<?>> ports = List.of(ApiUseCase.class, ApplicationUseCase.class, ConstraintUseCase.class,
        DepartmentUseCase.class, IdentityDirectoryUseCase.class, PermissionCheckUseCase.class,
        PermissionUseCase.class, RoleUseCase.class, SessionUseCase.class, UserUseCase.class);
    for (Class<?> port : ports) {
      assertThat(context.getBeansOfType(port).values()).as(port.getSimpleName()).singleElement()
          .satisfies(bean -> {
            Class<?> service = AopUtils.getTargetClass(bean);
            assertThat(service.getPackageName()).startsWith("com.rbac2.unified.service.fullpower.application.");
            assertThat(service.getDeclaredFields()).as(service.getSimpleName())
                .extracting(Field::getType)
                .extracting(Class::getPackageName)
                .doesNotContain("com.rbac2.unified.service.fullpower.domain.collaboration",
                    "com.rbac2.unified.service.fullpower.domain.repository",
                    "com.rbac2.unified.service.fullpower.domain.gateway");
          });
    }
  }
}
