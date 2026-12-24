package com.rbac2.unified;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rbac2.unified.infrastructure.persistence.entity.UserEntity;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.port.common.ResourceStatus;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ProtectedDataTest {
  private static String sample(int length, int marker) {
    byte[] bytes = new byte[length];
    bytes[0] = (byte) marker;
    return Base64.getEncoder().encodeToString(bytes);
  }

  @Test
  @DisplayName("BE-R11-03 两项配置解码后必须各为 32 字节且内容不同")
  void independentKeys() {
    String first = sample(32, 1);
    String second = sample(32, 2);
    assertThatCode(() -> new ProtectedData(first, second)).doesNotThrowAnyException();
    for (int length : List.of(31, 33)) {
      assertThatThrownBy(() -> new ProtectedData(sample(length, 1), second))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> new ProtectedData(first, sample(length, 2)))
          .isInstanceOf(IllegalArgumentException.class);
    }
    assertThatThrownBy(() -> new ProtectedData(first, first)).isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"id", "department", "username", "passwordHash", "name", "phone", "status"})
  @DisplayName("BE-R11-04 正常资料可读，单独改动任一受保护字段必须检出不一致")
  void changedProfileField(String field) {
    var data = new ProtectedData(sample(32, 1), sample(32, 2));
    byte[] original = data.profile(profile(""));
    data.verify(original, data.profile(profile("")));
    assertThatThrownBy(() -> data.verify(original, data.profile(profile(field))))
        .isInstanceOf(IllegalStateException.class);
  }

  // 固定两段密文字节，避免随机加密让未改动的字段也产生差异。
  private UserEntity profile(String changed) {
    var user = new UserEntity();
    user.setId(changed.equals("id") ? 2L : 1L);
    user.setDepartmentId(changed.equals("department") ? 2L : 1L);
    user.setUsername(changed.equals("username") ? "other" : "reader");
    user.setPasswordHash(changed.equals("passwordHash") ? "new" : "old");
    user.setNameCiphertext(changed.equals("name") ? new byte[]{3} : new byte[]{1});
    user.setPhoneCiphertext(changed.equals("phone") ? new byte[]{4} : new byte[]{2});
    user.setStatus(changed.equals("status") ? ResourceStatus.DISABLED : ResourceStatus.ACTIVE);
    return user;
  }
}
