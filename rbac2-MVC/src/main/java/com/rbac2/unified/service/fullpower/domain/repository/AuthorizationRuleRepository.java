package com.rbac2.unified.service.fullpower.domain.repository;

import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule;
import java.util.List;
import java.util.Optional;

/** 授权规则聚合的存取端口。 */
public interface AuthorizationRuleRepository {

  /** 按标识加载。 */
  Optional<AuthorizationRule> findById(Long id);

  /** 加载全部聚合。 */
  List<AuthorizationRule> findAll();

  /** 保存并返回生效的聚合。 */
  AuthorizationRule save(AuthorizationRule value);

  /** 删除当前聚合。 */
  void delete(AuthorizationRule value);
}
