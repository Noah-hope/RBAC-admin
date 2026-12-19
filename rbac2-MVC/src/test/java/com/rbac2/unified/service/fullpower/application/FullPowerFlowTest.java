package com.rbac2.unified.service.fullpower.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbac2.unified.service.fullpower.application.api.ApiCatalogService;
import com.rbac2.unified.service.fullpower.application.api.FullPowerApiApplicationService;
import com.rbac2.unified.service.fullpower.application.app.BusinessApplicationCatalogService;
import com.rbac2.unified.service.fullpower.application.app.FullPowerBusinessApplicationService;
import com.rbac2.unified.service.fullpower.application.auth.FullPowerIdentityDirectoryApplicationService;
import com.rbac2.unified.service.fullpower.application.auth.FullPowerPermissionCheckApplicationService;
import com.rbac2.unified.service.fullpower.application.auth.FullPowerSessionApplicationService;
import com.rbac2.unified.service.fullpower.application.auth.IdentityDirectoryCatalogService;
import com.rbac2.unified.service.fullpower.application.auth.PermissionCheckCatalogService;
import com.rbac2.unified.service.fullpower.application.auth.SessionCatalogService;
import com.rbac2.unified.service.fullpower.application.constraint.ConstraintCatalogService;
import com.rbac2.unified.service.fullpower.application.constraint.FullPowerConstraintApplicationService;
import com.rbac2.unified.service.fullpower.application.department.DepartmentCatalogService;
import com.rbac2.unified.service.fullpower.application.department.FullPowerDepartmentApplicationService;
import com.rbac2.unified.service.fullpower.application.permission.FullPowerPermissionApplicationService;
import com.rbac2.unified.service.fullpower.application.permission.PermissionCatalogService;
import com.rbac2.unified.service.fullpower.application.role.FullPowerRoleApplicationService;
import com.rbac2.unified.service.fullpower.application.role.RoleCatalogService;
import com.rbac2.unified.service.fullpower.application.user.FullPowerUserApplicationService;
import com.rbac2.unified.service.fullpower.application.user.UserCatalogService;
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
    assertService(context, ApiUseCase.class, FullPowerApiApplicationService.class,
        ApiCatalogService.class);
    assertService(context, ApplicationUseCase.class, FullPowerBusinessApplicationService.class,
        BusinessApplicationCatalogService.class);
    assertService(context, ConstraintUseCase.class, FullPowerConstraintApplicationService.class,
        ConstraintCatalogService.class);
    assertService(context, DepartmentUseCase.class, FullPowerDepartmentApplicationService.class,
        DepartmentCatalogService.class);
    assertService(context, IdentityDirectoryUseCase.class, FullPowerIdentityDirectoryApplicationService.class,
        IdentityDirectoryCatalogService.class);
    assertService(context, PermissionCheckUseCase.class, FullPowerPermissionCheckApplicationService.class,
        PermissionCheckCatalogService.class);
    assertService(context, PermissionUseCase.class, FullPowerPermissionApplicationService.class,
        PermissionCatalogService.class);
    assertService(context, RoleUseCase.class, FullPowerRoleApplicationService.class,
        RoleCatalogService.class);
    assertService(context, SessionUseCase.class, FullPowerSessionApplicationService.class,
        SessionCatalogService.class);
    assertService(context, UserUseCase.class, FullPowerUserApplicationService.class,
        UserCatalogService.class);
  }

  /** 检查实际用例实现仅通过对应目录取得已装配对象。 */
  private <T> void assertService(ApplicationContext context, Class<T> port, Class<? extends T> implementation,
      Class<?> catalog) {
    assertThat(context.getBeansOfType(port).values()).as(port.getSimpleName()).singleElement()
        .satisfies(bean -> assertThat(AopUtils.getTargetClass(bean)).isEqualTo(implementation));
    assertThat(implementation.getDeclaredFields()).as(implementation.getSimpleName())
        .filteredOn(field -> !field.getType().isPrimitive())
        .extracting(Field::getType)
        .containsOnly(catalog);
  }
}
