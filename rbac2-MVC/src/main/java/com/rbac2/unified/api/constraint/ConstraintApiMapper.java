package com.rbac2.unified.api.constraint;

import com.rbac2.unified.api.constraint.dto.ConstraintDTO;
import com.rbac2.unified.api.constraint.vo.ConstraintVO;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.RuleSpec;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.constraint.command.ConfigureConstraintCommand;
import com.rbac2.unified.service.port.constraint.query.ListConstraintsQuery;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 授权约束模块的请求与响应映射。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ConstraintApiMapper {

  /** 组装查询条件。 */
  public static ListConstraintsQuery toListConstraintsQuery(
      String keyword, TargetType targetType, String kind, ResourceStatus status, long page, int pageSize) {
    return new ListConstraintsQuery(keyword, targetType, kind, status, page, pageSize);
  }

  /** 根据请求类型构造对应的规则参数。 */
  public static ConfigureConstraintCommand toCommand(ConstraintDTO input) {
    return switch (input) {
      case ConstraintDTO.CardinalityDTO dto -> new ConfigureConstraintCommand(
          dto.name(), dto.targetType(), new RuleSpec.Cardinality(dto.memberId(), dto.maxCount()));
      case ConstraintDTO.MutexDTO dto -> new ConfigureConstraintCommand(
          dto.name(), dto.targetType(), new RuleSpec.Mutex(dto.memberIds()));
      case ConstraintDTO.CooccurrenceDTO dto -> new ConfigureConstraintCommand(
          dto.name(), dto.targetType(), new RuleSpec.Cooccurrence(dto.dependentId(), dto.requiredIds()));
    };
  }

  /** 将用例结果转换为响应。 */
  public static ConstraintVO toVO(ConstraintResult result) {
    return switch (result.rule()) {
      case RuleSpec.Cardinality rule -> new ConstraintVO.CardinalityVO(
          result.id(), result.status(), result.name(), result.targetType(),
          rule.memberId(), rule.maxCount(), toUsageVO(result.usage()));
      case RuleSpec.Mutex rule -> new ConstraintVO.MutexVO(
          result.id(), result.status(), result.name(), result.targetType(), rule.memberIds());
      case RuleSpec.Cooccurrence rule -> new ConstraintVO.CooccurrenceVO(
          result.id(), result.status(), result.name(), result.targetType(),
          rule.dependentId(), rule.requiredIds());
      default -> throw new IllegalStateException("未知约束类型");
    };
  }

  /** 保留占用总数，仅映射可见的持有人。 */
  private static ConstraintVO.UsageVO toUsageVO(ConstraintResult.Usage usage) {
    return new ConstraintVO.UsageVO(usage.count(), usage.holders().stream()
        .map(holder -> new ConstraintVO.HolderVO(holder.id(), holder.name()))
        .toList());
  }
}
