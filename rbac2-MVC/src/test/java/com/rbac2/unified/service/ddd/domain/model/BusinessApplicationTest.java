package com.rbac2.unified.service.ddd.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbac2.unified.service.port.common.ResourceStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("DDD 接入应用")
class BusinessApplicationTest {
  @Test
  @DisplayName("应用启停仅在状态实际改变时返回 true")
  void changeStatus() {
    BusinessApplication app = BusinessApplication.register("course", "课程");

    assertThat(app.changeStatus(ResourceStatus.ACTIVE)).isFalse();
    assertThat(app.changeStatus(ResourceStatus.DISABLED)).isTrue();
    assertThat(app.isActive()).isFalse();
    assertThat(app.changeStatus(ResourceStatus.DISABLED)).isFalse();
    assertThat(app.changeStatus(ResourceStatus.ACTIVE)).isTrue();
    assertThat(app.isActive()).isTrue();
  }
}
