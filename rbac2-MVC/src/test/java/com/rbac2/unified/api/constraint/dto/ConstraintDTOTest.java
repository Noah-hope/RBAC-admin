package com.rbac2.unified.api.constraint.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rbac2.unified.api.constraint.ConstraintVoMapper;
import com.rbac2.unified.service.port.constraint.RuleSpec;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 验证约束请求的类型映射和命令转换。 */
class ConstraintDTOTest {
  private final ObjectMapper mapper = new ObjectMapper();

  @Test
  @DisplayName("基数请求保留成员和数量上限")
  void cardinality() throws Exception {
    ConstraintDTO input = mapper.readValue("""
        {"name":"人数限制","targetType":"UR","kind":"CARDINALITY","memberId":1,"maxCount":5}
        """, ConstraintDTO.class);
    assertThat(input).isInstanceOf(ConstraintDTO.CardinalityDTO.class);
    assertThat(ConstraintVoMapper.toCommand(input).rule()).isEqualTo(new RuleSpec.Cardinality(1L, 5));
  }

  @Test
  @DisplayName("互斥请求保留成员集合")
  void mutex() throws Exception {
    ConstraintDTO input = mapper.readValue("""
        {"name":"岗位互斥","targetType":"UR","kind":"MUTEX","memberIds":[1,2]}
        """, ConstraintDTO.class);
    assertThat(input).isInstanceOf(ConstraintDTO.MutexDTO.class);
    assertThat(ConstraintVoMapper.toCommand(input).rule()).isEqualTo(new RuleSpec.Mutex(List.of(1L, 2L)));
  }

  @Test
  @DisplayName("共现请求保留依赖方向和前置项")
  void cooccurrence() throws Exception {
    ConstraintDTO input = mapper.readValue("""
        {"name":"审核前置","targetType":"RP","kind":"COOCCURRENCE","dependentId":3,"requiredIds":[1,2]}
        """, ConstraintDTO.class);
    assertThat(input).isInstanceOf(ConstraintDTO.CooccurrenceDTO.class);
    assertThat(ConstraintVoMapper.toCommand(input).rule()).isEqualTo(new RuleSpec.Cooccurrence(3L, List.of(1L, 2L)));
  }
}
