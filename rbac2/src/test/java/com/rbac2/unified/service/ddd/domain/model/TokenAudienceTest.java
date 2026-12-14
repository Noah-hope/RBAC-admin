package com.rbac2.unified.service.ddd.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.ManagementFailure.Reason;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 令牌受众单元测试：不启动 Spring，验证按令牌受众确定目标应用。 */
class TokenAudienceTest {
  @Test
  @DisplayName("RBAC0：未指定目标应用时使用令牌唯一的受众")
  void 未指定目标应用时使用唯一受众() {
    assertThat(new TokenAudience(List.of("course")).application(null)).isEqualTo("course");
    assertThat(new TokenAudience(List.of("course", "permission-center")).application("course"))
        .isEqualTo("course");
  }

  @Test
  @DisplayName("RBAC0：令牌适用多个应用时必须指定目标应用")
  void 多个受众时必须指定目标应用() {
    assertThatThrownBy(() -> new TokenAudience(List.of("course", "permission-center")).application(null))
        .isInstanceOfSatisfying(
            ManagementFailure.class,
            error -> {
              assertThat(error.reason()).isEqualTo(Reason.INVALID_REQUEST);
              assertThat(error.getMessage()).isEqualTo("请指定目标应用。");
            });
  }

  @Test
  @DisplayName("RBAC0：令牌不适用于目标应用时拒绝")
  void 令牌不适用于目标应用时拒绝() {
    assertThatThrownBy(() -> new TokenAudience(List.of("course")).application("permission-center"))
        .isInstanceOfSatisfying(
            ManagementFailure.class,
            error -> {
              assertThat(error.reason()).isEqualTo(Reason.APPLICATION_MISMATCH);
              assertThat(error.getMessage()).isEqualTo("令牌不适用于该应用。");
            });
  }
}
