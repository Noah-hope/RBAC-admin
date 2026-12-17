package com.rbac2.unified.api.constraint.vo;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rbac2.unified.api.constraint.ConstraintVoMapper;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.RuleSpec;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 比对完整响应，防止不同约束的字段混入同一对象。 */
class ConstraintVOTest {
  private final ObjectMapper mapper = new ObjectMapper();

  @Test
  @DisplayName("基数约束返回成员、上限和占用明细")
  void cardinality() throws Exception {
    ConstraintResult result = new ConstraintResult(1L, ResourceStatus.ACTIVE, "人数", TargetType.UR,
        new RuleSpec.Cardinality(2L, 5),
        new ConstraintResult.Usage(1, List.of(new ConstraintResult.Holder(3L, "张三"))));
    assertResponse(result, """
        {"id":1,"status":"ACTIVE","name":"人数","targetType":"UR","kind":"CARDINALITY",
         "memberId":2,"maxCount":5,"usage":{"count":1,"holders":[{"id":3,"name":"张三"}]}}
        """);
  }

  @Test
  @DisplayName("互斥约束只附带成员列表")
  void mutex() throws Exception {
    ConstraintResult result = new ConstraintResult(2L, ResourceStatus.DISABLED, "互斥", TargetType.UR,
        new RuleSpec.Mutex(List.of(1L, 2L)), null);
    assertResponse(result, """
        {"id":2,"status":"DISABLED","name":"互斥","targetType":"UR","kind":"MUTEX","memberIds":[1,2]}
        """);
  }

  @Test
  @DisplayName("共现约束区分依赖项和全部前置项")
  void cooccurrence() throws Exception {
    ConstraintResult result = new ConstraintResult(3L, ResourceStatus.ACTIVE, "前置", TargetType.RP,
        new RuleSpec.Cooccurrence(7L, List.of(4L, 5L)), null);
    assertResponse(result, """
        {"id":3,"status":"ACTIVE","name":"前置","targetType":"RP","kind":"COOCCURRENCE",
         "dependentId":7,"requiredIds":[4,5]}
        """);
  }

  /** 按实际响应对象序列化，忽略属性顺序。 */
  private void assertResponse(ConstraintResult result, String expected) throws Exception {
    String json = mapper.writeValueAsString(ConstraintVoMapper.toVO(result));
    assertThat(mapper.readTree(json)).isEqualTo(mapper.readTree(expected));
  }
}
