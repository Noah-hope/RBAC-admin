package com.rbac2.unified.service.fullpower.domain.constraint;

import com.rbac2.unified.service.fullpower.domain.constraint.CooccurrenceRule.Relation;
import com.rbac2.unified.service.fullpower.domain.constraint.CooccurrenceRule.State;
import com.rbac2.unified.service.shared.Cooccurrence;
import java.util.List;
import java.util.Optional;

/** FullPower 共现聚合的存取端口。 */
public interface CooccurrenceRuleRepository {
  /** 获得与现有规则和授权变更共用的事务写锁。 */
  void lockChanges();

  /** 根据 ID 还原共现规则。 */
  Optional<State> findById(long id);

  /** 读取同一授权关系下的全部依赖配置，包含停用规则。 */
  List<Cooccurrence> configuredDependencies(Relation relation);

  /** 同时写入规则、依赖项和全部前置项，返回分配 ID 后的快照。 */
  State add(State state);

  /** 持久化已通过存量授权检查的启用状态。 */
  void enable(long id);
}
