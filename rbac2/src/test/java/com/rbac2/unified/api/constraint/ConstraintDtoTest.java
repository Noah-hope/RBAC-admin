package com.rbac2.unified.api.constraint;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rbac2.unified.api.constraint.dto.ConstraintDTO;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

/** 检查共现提交格式和普通成员配置的边界。 */
class ConstraintDtoTest {
  private final ObjectMapper json = new ObjectMapper().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

  @Test
  @DisplayName("T22 允许一个依赖项和多个前置项，拒绝混入普通成员")
  void acceptsOnlyDirectionalCooccurrenceInput() throws Exception {
    String payload = """
        {"name":"共现","type":"CO_OCCURRENCE","relation":"USER_ROLE","status":"ACTIVE",
         %s}
        """;
    try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
      assertThat(factory.getValidator().validate(json.readValue(
          payload.formatted("\"dependentMemberId\":22,\"prerequisiteMemberIds\":[11,33]"), ConstraintDTO.class)))
          .isEmpty();
      assertThat(factory.getValidator().validate(json.readValue(
          payload.formatted("\"memberIds\":[11,22]"), ConstraintDTO.class))).isNotEmpty();
      assertThat(factory.getValidator().validate(json.readValue(
          payload.formatted("\"dependentMemberId\":22,\"prerequisiteMemberIds\":[11],\"memberIds\":[11,22]"),
          ConstraintDTO.class))).isNotEmpty();
    }
  }
}
