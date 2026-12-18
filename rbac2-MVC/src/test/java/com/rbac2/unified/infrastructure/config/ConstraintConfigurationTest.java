package com.rbac2.unified.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule;
import com.rbac2.unified.service.ddd.domain.model.ConstraintPolicy;
import com.rbac2.unified.service.port.constraint.TargetType;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** 检查两套约束策略在同一个容器中的装配与隔离。 */
class ConstraintConfigurationTest {
  private final ApplicationContextRunner context = new ApplicationContextRunner()
      .withUserConfiguration(DddConstraintConfiguration.class, FullPowerConstraintConfiguration.class);

  @Test
  @DisplayName("DDD 与 FullPower 分别注册基数、互斥和共现策略")
  void builtInPolicies() {
    context.run(beans -> {
      assertThat(beans.getBeansOfType(ConstraintPolicy.class).values())
          .extracting(ConstraintPolicy::kind)
          .containsExactlyInAnyOrder("CARDINALITY", "MUTEX", "COOCCURRENCE");
      assertThat(beans.getBeansOfType(com.rbac2.unified.service.fullpower.domain.model.ConstraintPolicy.class).values())
          .extracting(policy -> policy.kind())
          .containsExactlyInAnyOrder("CARDINALITY", "MUTEX", "COOCCURRENCE");
    });
  }

  @Test
  @DisplayName("两套领域服务分别调用本套实现新增的同名策略")
  void independentExtensions() {
    ConstraintPolicy ddd = mock(ConstraintPolicy.class);
    com.rbac2.unified.service.fullpower.domain.model.ConstraintPolicy fullPower =
        mock(com.rbac2.unified.service.fullpower.domain.model.ConstraintPolicy.class);
    when(ddd.kind()).thenReturn("EXTRA");
    when(fullPower.kind()).thenReturn("EXTRA");

    context.withBean("dddExtra", ConstraintPolicy.class, () -> ddd)
        .withBean("fullPowerExtra", com.rbac2.unified.service.fullpower.domain.model.ConstraintPolicy.class,
            () -> fullPower)
        .run(beans -> {
          AuthorizationRule first = AuthorizationRule.create("扩展", "EXTRA", TargetType.UR, null, Set.of());
          beans.getBean(AuthorizationConstraints.class).validateConfiguration(List.of(first));
          verify(ddd).validateConfiguration(first, List.of(first));

          com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule second =
              com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.create(
                  "扩展", "EXTRA", TargetType.UR, null, Set.of());
          beans.getBean(com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints.class)
              .validateConfiguration(List.of(second));
          verify(fullPower).validateConfiguration(second, List.of(second));
        });
  }
}
