package com.rbac2.unified.service.fullpower.application.constraint;

import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.MemberKind;
import com.rbac2.unified.service.port.constraint.RuleSpec;
import com.rbac2.unified.service.port.constraint.TargetType;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** 每种约束独立转换用例参数和领域配置，校验算法由领域策略负责。 */
interface RuleMapping<T extends RuleSpec> {

  /** 对应用例参数类型。 */
  Class<T> type();

  /** 对应领域规则标识。 */
  String kind();

  /** 组装候选配置。 */
  AuthorizationRule create(String name, TargetType target, T spec);

  /** 还原用例参数。 */
  T read(AuthorizationRule rule);

  /** 基数规则只引用一个成员。 */
  @Component
  @ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
  class CardinalityMapping implements RuleMapping<RuleSpec.Cardinality> {

    @Override
    public Class<RuleSpec.Cardinality> type() {
      return RuleSpec.Cardinality.class;
    }

    @Override
    public String kind() {
      return AuthorizationRule.CARDINALITY;
    }

    @Override
    public AuthorizationRule create(String name, TargetType target, RuleSpec.Cardinality spec) {
      return AuthorizationRule.cardinality(name, target, spec.memberId(), spec.maxCount());
    }

    @Override
    public RuleSpec.Cardinality read(AuthorizationRule rule) {
      return new RuleSpec.Cardinality(rule.ids(MemberKind.MEMBER).iterator().next(), rule.getMaxCount());
    }
  }

  /** 互斥规则的成员地位相同。 */
  @Component
  @ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
  class MutexMapping implements RuleMapping<RuleSpec.Mutex> {

    @Override
    public Class<RuleSpec.Mutex> type() {
      return RuleSpec.Mutex.class;
    }

    @Override
    public String kind() {
      return AuthorizationRule.MUTEX;
    }

    @Override
    public AuthorizationRule create(String name, TargetType target, RuleSpec.Mutex spec) {
      return AuthorizationRule.mutex(name, target, Set.copyOf(spec.memberIds()));
    }

    @Override
    public RuleSpec.Mutex read(AuthorizationRule rule) {
      return new RuleSpec.Mutex(rule.ids(MemberKind.MEMBER).stream().sorted().toList());
    }
  }

  /** 共现规则区分依赖项和前置项。 */
  @Component
  @ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
  class CooccurrenceMapping implements RuleMapping<RuleSpec.Cooccurrence> {

    @Override
    public Class<RuleSpec.Cooccurrence> type() {
      return RuleSpec.Cooccurrence.class;
    }

    @Override
    public String kind() {
      return AuthorizationRule.COOCCURRENCE;
    }

    @Override
    public AuthorizationRule create(String name, TargetType target, RuleSpec.Cooccurrence spec) {
      return AuthorizationRule.requires(name, target, spec.dependentId(), Set.copyOf(spec.requiredIds()));
    }

    @Override
    public RuleSpec.Cooccurrence read(AuthorizationRule rule) {
      return new RuleSpec.Cooccurrence(rule.ids(MemberKind.DEPENDENT).iterator().next(),
          rule.ids(MemberKind.REQUIRED).stream().sorted().toList());
    }
  }
}
