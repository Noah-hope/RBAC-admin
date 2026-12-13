package com.rbac2.unified.service.ddd.domain.constraint;

import com.rbac2.unified.service.ddd.domain.shared.DomainException;
import com.rbac2.unified.service.ddd.domain.shared.ResourceStatus;
import com.rbac2.unified.service.shared.Cooccurrence;
import java.util.List;

/** 授权约束聚合，成员通过角色或权限 ID 引用。 */
public record AuthorizationRule(Long id, String name, Type type, Relation relation,
                                ResourceStatus status, List<Long> memberIds, Integer limit,
                                Cooccurrence dependency) {

  public AuthorizationRule {
    memberIds = List.copyOf(memberIds);
  }

  /** 约束涉及的授权关系。 */
  public enum Relation {
    USER_ROLE,
    ROLE_PERMISSION
  }

  /** 约束类型及其校验范围。 */
  public enum Type {
    CARDINALITY,
    MUTUAL_EXCLUSION,
    CO_OCCURRENCE;

    /** 决定本规则统计持有人还是同一主体所获的组内成员。 */
    public boolean countsHolders() {
      return this == CARDINALITY;
    }

    /** 角色互斥还限定单个角色的继承组合。 */
    public boolean checksRoleHierarchy() {
      return this == MUTUAL_EXCLUSION;
    }
  }

  /** 编辑规则时保留已有类型，避免改变成员和上限的含义。 */
  public void requireSameType(AuthorizationRule proposed) {
    if (type != proposed.type()) {
      throw new DomainException(DomainException.Reason.INVALID_REQUEST, "约束类型不能修改。");
    }
  }

  /** 启停状态变化生成新的聚合状态。 */
  public AuthorizationRule withStatus(ResourceStatus newStatus) {
    return new AuthorizationRule(id, name, type, relation, newStatus, memberIds, limit, dependency);
  }

  /** 规则引用的全部资源，用于跨聚合存在性检查。 */
  public List<Long> referencedIds() {
    return dependency == null ? memberIds : dependency.referencedIds();
  }
}
