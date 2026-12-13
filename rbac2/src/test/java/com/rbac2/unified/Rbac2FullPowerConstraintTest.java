package com.rbac2.unified;

import com.rbac2.unified.service.port.constraint.ConstraintUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** 在正常应用中切换共现配置的实现，复用同一份 HTTP 验收。 */
@ActiveProfiles(profiles = {"structured", "fullpower"}, inheritProfiles = false)
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:rbac2-fullpower-constraint;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
class Rbac2FullPowerConstraintTest extends Rbac2StructuredTest {
  @MockitoSpyBean(name = "structuredConstraintService")
  private ConstraintUseCase baseConstraints;

  /** 验证配置、列表、详情、启用、编辑和删除均在 FullPower 入口完成。 */
  @Override
  @Test
  @DisplayName("T22 FullPower 独立执行共现配置的完整流程")
  void configuresDirectionalCooccurrence() throws Exception {
    super.configuresDirectionalCooccurrence();
    assertIndependentManagement();
  }

  /** 复用基数验收，验证查询和配置由 FullPower 处理。 */
  @Override
  @Test
  void permissionCardinalityCountsDirectGrantsOnly() throws Exception {
    super.permissionCardinalityCountsDirectGrantsOnly();
    assertIndependentManagement();
  }

  /** 复用基数、互斥与共现的规则配置和冲突验收。 */
  @Override
  @Test
  void validatesBothRoleGroupRules() throws Exception {
    super.validatesBothRoleGroupRules();
    assertIndependentManagement();
  }

  private void assertIndependentManagement() {
    verify(baseConstraints, never()).list(any(), any());
    verify(baseConstraints, never()).get(any(), any());
    verify(baseConstraints, never()).save(any(), nullable(Long.class), any());
    verify(baseConstraints, never()).changeStatus(any(), anyLong(), anyString());
    verify(baseConstraints, never()).delete(any(), anyLong());
  }
}
