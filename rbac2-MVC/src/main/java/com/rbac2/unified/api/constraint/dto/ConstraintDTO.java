package com.rbac2.unified.api.constraint.dto;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.rbac2.unified.service.port.constraint.TargetType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.hibernate.validator.constraints.UniqueElements;

/** 使用规则类型选择对应的请求字段。 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
@JsonSubTypes({
    @JsonSubTypes.Type(value = ConstraintDTO.CardinalityDTO.class, name = "CARDINALITY"),
    @JsonSubTypes.Type(value = ConstraintDTO.MutexDTO.class, name = "MUTEX"),
    @JsonSubTypes.Type(value = ConstraintDTO.CooccurrenceDTO.class, name = "COOCCURRENCE")
})
public sealed interface ConstraintDTO {
  /** 基数约束。 */
  record CardinalityDTO(
      @Size(min = 1, max = 24, message = "约束名称长度须为 {min} 至 {max} 个字符")
      @NotBlank(message = "约束名称不能为空")
      String name,
      @NotNull(message = "约束对象类型不能为空")
      TargetType targetType,
      @NotNull(message = "约束成员 ID 不能为空")
      @Positive(message = "约束成员 ID 必须大于 0")
      Long memberId,
      @NotNull(message = "数量上限不能为空")
      @Min(value = 0, message = "数量上限不能小于 {value}")
      Integer maxCount) implements ConstraintDTO {
  }

  /** 互斥约束。 */
  record MutexDTO(
      @Size(min = 1, max = 24, message = "约束名称长度须为 {min} 至 {max} 个字符")
      @NotBlank(message = "约束名称不能为空")
      String name,
      @NotNull(message = "约束对象类型不能为空")
      TargetType targetType,
      @NotNull(message = "必须提供约束成员 ID 列表")
      @UniqueElements(message = "约束成员 ID 不能重复")
      @Size(min = 2, message = "约束成员 ID 至少需要 {min} 项")
      List<@NotNull(message = "约束成员 ID 不能为空") @Positive(message = "约束成员 ID 必须大于 0") Long> memberIds) implements ConstraintDTO {
  }

  /** 共现约束。 */
  record CooccurrenceDTO(
      @Size(min = 1, max = 24, message = "约束名称长度须为 {min} 至 {max} 个字符")
      @NotBlank(message = "约束名称不能为空")
      String name,
      @NotNull(message = "约束对象类型不能为空")
      TargetType targetType,
      @NotNull(message = "依赖项 ID 不能为空")
      @Positive(message = "依赖项 ID 必须大于 0")
      Long dependentId,
      @NotNull(message = "必须提供前置项 ID 列表")
      @UniqueElements(message = "前置项 ID 不能重复")
      @Size(min = 1, message = "前置项 ID 至少需要 {min} 项")
      List<@NotNull(message = "前置项 ID 不能为空") @Positive(message = "前置项 ID 必须大于 0") Long> requiredIds) implements ConstraintDTO {
  }
}
