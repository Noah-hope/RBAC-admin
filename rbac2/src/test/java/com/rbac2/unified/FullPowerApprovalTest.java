package com.rbac2.unified;

import com.rbac2.unified.service.port.request.PermissionRequestUseCase;
import com.rbac2.unified.service.port.request.RoleCreationRequestUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.mockito.Mockito.verifyNoInteractions;

/** 复用审批的 HTTP 回滚验收，并验证业务入口未委托旧实现。 */
@ActiveProfiles(profiles = {"structured", "fullpower"}, inheritProfiles = false)
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:fp-approval;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "rbac.constraint.fullpower.enabled=true"
})
class FullPowerApprovalTest extends Rbac2StructuredTest {
  @MockitoSpyBean(name = "structuredRoleCreationRequestService")
  private RoleCreationRequestUseCase previousRoleCreation;

  @MockitoSpyBean(name = "structuredPermissionRequestService")
  private PermissionRequestUseCase previousPermissionRequests;

  /** 角色创建批准遇到约束冲突后，申请仍待审核，角色没有保存。 */
  @Override
  @Test
  void rollsBackRoleCreationApprovalOnMissingCooccurrence() throws Exception {
    super.rollsBackRoleCreationApprovalOnMissingCooccurrence();
    verifyNoInteractions(previousRoleCreation);
  }

  /** 权限申请批准遇到约束冲突后，申请和原有授权均保留。 */
  @Override
  @Test
  void rollsBackPermissionApprovalOnMissingCooccurrence() throws Exception {
    super.rollsBackPermissionApprovalOnMissingCooccurrence();
    verifyNoInteractions(previousPermissionRequests);
  }
}
