package com.rbac2.unified.service.fullpower.domain.constraint;

import com.rbac2.unified.service.fullpower.domain.constraint.CooccurrenceRule.Relation;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 为共现规则提供真实资源名称与有效授权快照。 */
public interface CooccurrenceAuthorizationGateway {
  /** 角色或带所属应用的权限。 */
  record Member(long id, String name, Long applicationId, String applicationName) {}

  /** 将用户或角色与当前有效授权关联起来。 */
  record Subject(long id, String name, Set<Long> effectiveMemberIds) {}

  /** 查询存在且适用于指定关系的成员。 */
  Map<Long, Member> members(Relation relation, List<Long> ids);

  /** 查询有效拥有依赖项的主体及其有效授权。 */
  List<Subject> holders(Relation relation, long dependentMemberId);
}
