package com.rbac2.unified.service.ddd.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbac2.unified.service.ddd.application.api.DddApiApplicationService;
import com.rbac2.unified.service.ddd.application.app.DddBusinessApplicationService;
import com.rbac2.unified.service.ddd.application.auth.DddIdentityDirectoryApplicationService;
import com.rbac2.unified.service.ddd.application.auth.DddPermissionCheckApplicationService;
import com.rbac2.unified.service.ddd.application.auth.DddSessionApplicationService;
import com.rbac2.unified.service.ddd.application.constraint.DddConstraintApplicationService;
import com.rbac2.unified.service.ddd.application.department.DddDepartmentApplicationService;
import com.rbac2.unified.service.ddd.application.permission.DddPermissionApplicationService;
import com.rbac2.unified.service.ddd.application.role.DddRoleApplicationService;
import com.rbac2.unified.service.ddd.application.user.DddUserApplicationService;
import com.rbac2.unified.service.ddd.domain.gateway.PermissionCatalogGateway;
import com.rbac2.unified.service.port.ServiceFlowContract;
import com.rbac2.unified.service.port.api.ApiUseCase;
import com.rbac2.unified.service.port.app.ApplicationUsageGateway;
import com.rbac2.unified.service.port.app.ApplicationUseCase;
import com.rbac2.unified.service.port.auth.IdentityDirectoryUseCase;
import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.constraint.ConstraintUseCase;
import com.rbac2.unified.service.port.department.DepartmentUsageGateway;
import com.rbac2.unified.service.port.department.DepartmentUseCase;
import com.rbac2.unified.service.port.permission.PermissionUsageGateway;
import com.rbac2.unified.service.port.permission.PermissionUseCase;
import com.rbac2.unified.service.port.role.RoleUsageGateway;
import com.rbac2.unified.service.port.role.RoleUseCase;
import com.rbac2.unified.service.port.user.UserUseCase;
import java.lang.reflect.Field;
import java.util.Set;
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
  @DisplayName("DDD 用例唯一装配，应用服务按业务范围直接持有引用查询和完整目录端口")
  void strategy(
      @Autowired
      ApplicationContext context) {
    assertService(context, ApiUseCase.class, DddApiApplicationService.class,
        PermissionCatalogGateway.class);
    assertService(context, ApplicationUseCase.class, DddBusinessApplicationService.class,
        ApplicationUsageGateway.class, PermissionCatalogGateway.class);
    assertService(context, ConstraintUseCase.class, DddConstraintApplicationService.class,
        PermissionCatalogGateway.class);
    assertService(context, DepartmentUseCase.class, DddDepartmentApplicationService.class,
        DepartmentUsageGateway.class);
    assertService(context, IdentityDirectoryUseCase.class, DddIdentityDirectoryApplicationService.class);
    assertService(context, PermissionCheckUseCase.class, DddPermissionCheckApplicationService.class);
    assertService(context, PermissionUseCase.class, DddPermissionApplicationService.class,
        PermissionUsageGateway.class, PermissionCatalogGateway.class);
    assertService(context, RoleUseCase.class, DddRoleApplicationService.class,
        RoleUsageGateway.class, PermissionCatalogGateway.class);
    assertService(context, SessionUseCase.class, DddSessionApplicationService.class,
        PermissionCatalogGateway.class);
    assertService(context, UserUseCase.class, DddUserApplicationService.class);
  }

  /** 检查实际用例实现直接持有编排所需的查询端口。 */
  private <T> void assertService(ApplicationContext context, Class<T> port, Class<? extends T> implementation,
      Class<?>... gateways) {
    assertThat(context.getBeansOfType(port).values()).as(port.getSimpleName()).singleElement()
        .satisfies(bean -> assertThat(AopUtils.getTargetClass(bean)).isEqualTo(implementation));
    Set<Class<?>> queryPorts = Set.of(DepartmentUsageGateway.class, ApplicationUsageGateway.class,
        PermissionUsageGateway.class, RoleUsageGateway.class, PermissionCatalogGateway.class);
    assertThat(implementation.getDeclaredFields()).as(implementation.getSimpleName())
        .extracting(Field::getType)
        .filteredOn(queryPorts::contains)
        .containsExactlyInAnyOrder(gateways);
  }
}
