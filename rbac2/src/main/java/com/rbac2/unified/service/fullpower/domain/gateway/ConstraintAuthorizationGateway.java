package com.rbac2.unified.service.fullpower.domain.gateway;

import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints.Grant;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints.Member;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints.Subject;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.Relation;
import java.util.List;
import java.util.Map;

/** 为授权约束提供当前资源、人数和有效授权。 */
public interface ConstraintAuthorizationGateway {

  /** 只返回存在且适用于指定关系的成员。 */
  Map<Long, Member> members(Relation relation, List<Long> ids);

  /** 仅供本轮校验使用，授权发生变更后须重新获取。 */
  Snapshot snapshot();

  /** 同一次授权检查内复用的只读快照。 */
  interface Snapshot {
    /** 返回用户角色的有效持有人或权限的直接配置角色。 */
    List<Subject> holders(Relation relation, long memberId);

    /** 加载组规则需要检查的主体及成员。 */
    List<Grant> grants(Relation relation, boolean includeConfiguredInheritance);
  }
}
