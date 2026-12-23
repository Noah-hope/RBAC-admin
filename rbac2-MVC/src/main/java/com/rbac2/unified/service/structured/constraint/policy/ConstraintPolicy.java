package com.rbac2.unified.service.structured.constraint.policy;

import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMemberEntity.MemberKind;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMemberEntity;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintRuleEntity;
import com.rbac2.unified.service.port.constraint.RuleConflict;
import com.rbac2.unified.service.port.constraint.RuleSpec;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Usage;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** 每种策略负责自身的配置、持有量查询和授权校验。 */
public interface ConstraintPolicy {
  /** 策略生成的存储参数，切换类型时一并覆盖旧上限和成员用途。 */
  record Configuration(Map<Long, MemberKind> members, Integer maxCount) {
  }

  /** 规则持久化使用的类型标识。 */
  String kind();

  /** 该策略接收的规则参数类型。 */
  Class<? extends RuleSpec> type();

  /** 将规则参数转换为待保存的成员和上限。 */
  Configuration encode(RuleSpec spec);

  /** 成员存在性已确认，只有涉及其他规则时才需要进一步检查。 */
  default void validateConfiguration(Long replacing, TargetType target, RuleSpec spec) {
  }

  /** 从规则及成员记录还原规则参数。 */
  RuleSpec decode(ConstraintRuleEntity rule, List<ConstraintMemberEntity> members);

  /** 默认无需统计持有量，由需要统计的策略按成员调用查询。 */
  default Usage usage(RuleSpec spec, Function<Long, Usage> lookup) {
    return null;
  }

  /** 是否需要统计全局持有者，默认只检查受影响对象。 */
  default boolean global() {
    return false;
  }

  /** 返回冲突对象与涉及的成员，满足约束时返回空值。 */
  RuleConflict violation(ConstraintRuleEntity rule, List<ConstraintMemberEntity> members,
      Map<Long, Set<Long>> assignments);
}
