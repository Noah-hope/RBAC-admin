package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.port.constraint.RuleConflict;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 授权约束策略。持有者编号映射到去重后的角色或权限集合。 */
public interface ConstraintPolicy {
  /** 规则标识。 */
  String kind();

  /** 校验单条规则和同一关系下的其他配置。 */
  void validateConfiguration(AuthorizationRule rule, List<AuthorizationRule> rules);

  /** 按整批变更后的集合计算违规。 */
  List<RuleConflict> evaluate(AuthorizationRule rule, Map<Long, Set<Long>> effective,
      Map<Long, Set<Long>> direct);
}
