package com.rbac2.unified;

import com.rbac2.unified.service.port.role.RoleUseCase;
import com.rbac2.unified.service.port.permission.AuthorizationQueryUseCase;
import com.rbac2.unified.service.port.user.UserAuthorizationUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;

/** 用实际 HTTP 写入验证 FullPower 角色配置及用户授权。 */
@ActiveProfiles(profiles = {"structured", "fullpower"}, inheritProfiles = false)
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:fp-authorization;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "rbac.constraint.fullpower.enabled=true"
})
class FullPowerAuthorizationTest extends Rbac2StructuredTest {
  @MockitoSpyBean(name = "structuredUserAuthorizationService")
  private UserAuthorizationUseCase previousAuthorization;

  @MockitoSpyBean(name = "structuredRoleService")
  private RoleUseCase previousRoles;

  @MockitoSpyBean(name = "structuredAuthorizationQueryService")
  private AuthorizationQueryUseCase previousDetails;

  /** 批量分配计入继承角色，超额时整批回滚。 */
  @Override
  @Test
  void cardinalityCountsInheritedHoldersAndRollsBackBatch() throws Exception {
    super.cardinalityCountsInheritedHoldersAndRollsBackBatch();
    verifyNoInteractions(previousAuthorization, previousRoles);
  }

  /** 角色继承及用户直接授权执行互斥和方向性共现校验。 */
  @Override
  @Test
  void validatesBothRoleGroupRules() throws Exception {
    super.validatesBothRoleGroupRules();
    verifyNoInteractions(previousAuthorization, previousRoles);
  }

  /** 用户授权详情由 FullPower 读取并校验权限来源。 */
  @Override
  @Test
  void returnsAuthorizationDetailsAndAccessPreview() throws Exception {
    super.returnsAuthorizationDetailsAndAccessPreview();
    verify(previousDetails, never()).user(any(), anyLong());
  }
}
