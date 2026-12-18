package com.rbac2.unified.service.structured.permission;

import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.rbac2.unified.service.port.permission.PermissionUseCaseContract;
import com.rbac2.unified.service.structured.constraint.StructuredConstraints;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** 使用结构化服务验证权限用例。 */
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:structuredPermissions;MODE=MySQL")
@Import(StructuredPermissionService.class)
class StructuredPermissionServiceTest extends PermissionUseCaseContract {
  @MockitoBean
  private StructuredConstraints constraints;

  @Override
  protected void verifyChecks(int count) {
    if (count == 0) {
      verifyNoInteractions(constraints);
    } else {
      verify(constraints, times(count)).validateRolePermissions();
    }
  }
}
