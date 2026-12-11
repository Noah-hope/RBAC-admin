package com.rbac2.unified;

import com.rbac2.unified.service.port.constraint.ConstraintUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** 在正常应用中切换共现配置的实现，复用同一份 HTTP 验收。 */
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:rbac2-fullpower-constraint;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "rbac.constraint.fullpower.enabled=true"
})
class Rbac2FullPowerConstraintTest extends Rbac2CooccurrenceContract {
  @MockitoSpyBean(name = "structuredConstraintService")
  private ConstraintUseCase baseline;

  /** 现有字段和失败结果保持相同，共现首版由 FullPower 实际执行。 */
  @Override
  @Test
  @DisplayName("T22 FullPower 接管共现规则新增、详情与启用")
  void configuresDirectionalCooccurrence() throws Exception {
    super.configuresDirectionalCooccurrence();
    verify(baseline, never()).save(any(), isNull(), any());
    verify(baseline, never()).get(any(), any());
    verify(baseline, never()).changeStatus(any(), anyLong(), eq("ACTIVE"));
  }
}
