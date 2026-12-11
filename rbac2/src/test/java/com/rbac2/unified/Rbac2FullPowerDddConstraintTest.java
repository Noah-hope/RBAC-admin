package com.rbac2.unified;

import com.rbac2.unified.service.fullpower.application.constraint.FullPowerConstraintService;
import com.rbac2.unified.service.port.constraint.ConstraintUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import static org.assertj.core.api.Assertions.assertThat;

/** 在 DDD Profile 上启用 FullPower 共现配置并执行共享验收。 */
@ActiveProfiles(profiles = "ddd", inheritProfiles = false)
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:rbac2-fullpower-ddd;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "rbac.constraint.fullpower.enabled=true"
})
class Rbac2FullPowerDddConstraintTest extends Rbac2CooccurrenceContract {
  @Autowired
  private ConstraintUseCase selected;

  /** 共享 Controller 在 DDD Profile 下同样注入 FullPower 入口。 */
  @Test
  @DisplayName("T22 DDD Profile 可以按模块切换到 FullPower 共现配置")
  void selectsFullPowerForConstraintManagement() {
    assertThat(AopUtils.getTargetClass(selected)).isEqualTo(FullPowerConstraintService.class);
  }
}
