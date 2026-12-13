package com.rbac2.unified.service.fullpower.domain.constraint;

import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationRule.Relation;
import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationRule.State;
import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationRule.Type;
import com.rbac2.unified.service.shared.Cooccurrence;
import java.util.List;
import java.util.Optional;

/** 授权约束配置仓储，复用与授权变更一致的锁。 */
public interface AuthorizationRuleRepository {
  /** 一页规则的状态及总条数。 */
  record RulePage(List<State> rules, long total) {}

  /** 串行化约束配置与影响存量授权的事务。 */
  void lockChanges();

  /** 查询单条约束配置。 */
  Optional<State> findById(long id);

  /** 查找待校验的全部已启用规则，可限定授权关系。 */
  List<State> enabled(Relation relation);

  /** 分页查找满足筛选条件的配置。 */
  RulePage search(Type type, Relation relation, Boolean enabled, int page, int pageSize);

  /** 查找同一关系下除待编辑规则之外的依赖边。 */
  List<Cooccurrence> dependencies(Relation relation, Long excludedId);

  /** 新建或完整替换规则。 */
  State save(State state);

  /** 单独更新状态并保留配置。 */
  void updateStatus(long id, boolean enabled);

  /** 删除规则及成员。 */
  void delete(long id);
}
