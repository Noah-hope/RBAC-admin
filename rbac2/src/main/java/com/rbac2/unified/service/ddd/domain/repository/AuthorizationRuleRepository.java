package com.rbac2.unified.service.ddd.domain.repository;

import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule.Relation;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule.Type;
import com.rbac2.unified.service.ddd.domain.model.AuthorizationRule;
import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import com.rbac2.unified.service.ddd.domain.model.ResourceStatus;
import java.util.List;
import java.util.Optional;

/** 约束聚合的存取契约。 */
public interface AuthorizationRuleRepository {
  /** 更新规则或授权关系前获取同一事务的写锁。 */
  void lockChanges();

  /** 按条件分页查找规则。 */
  DomainPage<AuthorizationRule> search(Type type, Relation relation, ResourceStatus status, int page, int pageSize);

  /** 加载规则及全部成员。 */
  Optional<AuthorizationRule> findById(long id);

  /** 加载参与授权校验的规则。 */
  List<AuthorizationRule> findActive();

  /** 加载同一授权关系的共现配置，用于判断依赖图能否加入新边。 */
  List<AuthorizationRule> findCooccurrences(Relation relation);

  /** 保存规则聚合并返回带持久化 ID 的状态。 */
  AuthorizationRule save(AuthorizationRule rule);

  /** 同时移除规则和成员。 */
  void delete(AuthorizationRule rule);
}
