package com.rbac2.unified.service.fullpower.domain.constraint;

import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationRule.Relation;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 为授权约束提供当前资源、人数和有效授权。 */
public interface ConstraintAuthorizationGateway {
  /** 可配置的角色或应用权限。 */
  record Member(long id, String name, Long applicationId, String applicationName) {}

  /** 持有角色的用户或配置权限的角色。 */
  record Subject(long id, String name, Long departmentId) {}

  /** 主体的授权图中可用于规则判定的成员。 */
  record Grant(Subject subject, Set<Long> members) {}

  /** 只返回存在且适用于指定关系的成员。 */
  Map<Long, Member> members(Relation relation, List<Long> ids);

  /** 仅供本轮校验使用，授权发生变更后须重新获取。 */
  Snapshot snapshot();

  interface Snapshot {
    /** 返回用户角色的有效持有人或权限的直接配置角色。 */
    List<Subject> holders(Relation relation, long memberId);

    /** 加载组规则需要检查的主体及成员。 */
    List<Grant> grants(Relation relation, boolean includeConfiguredInheritance);
  }
}
