package com.rbac.rbac1unified.service.ddd.domain.constraint;

import com.rbac.rbac1unified.service.ddd.domain.shared.ResourceStatus;
import java.util.List;

/** 授权约束聚合，成员通过角色或权限 ID 引用。 */
public record AuthorizationRule(Long id, String name, Type type, Relation relation,
                                ResourceStatus status, List<Long> memberIds, Integer limit) {

  public AuthorizationRule {
    memberIds = List.copyOf(memberIds);
  }

  /** 约束涉及的授权关系。 */
  public enum Relation {
    USER_ROLE,
    ROLE_PERMISSION
  }

  /** 每种约束独立定义违反条件和校验范围。 */
  public enum Type {
    CARDINALITY(true, false, false, (present, size, limit) -> present > limit),
    MUTUAL_EXCLUSION(false, true, false, (present, size, limit) -> present > 1),
    CO_OCCURRENCE(false, false, true, (present, size, limit) -> present > 0 && present < size);

    private final boolean countsHolders;
    private final boolean checksRoleHierarchy;
    private final boolean showsMissingMembers;
    private final Policy policy;

    Type(boolean countsHolders, boolean checksRoleHierarchy, boolean showsMissingMembers, Policy policy) {
      this.countsHolders = countsHolders;
      this.checksRoleHierarchy = checksRoleHierarchy;
      this.showsMissingMembers = showsMissingMembers;
      this.policy = policy;
    }

    /** 决定本规则统计持有人还是同一主体所获的组内成员。 */
    public boolean countsHolders() {
      return countsHolders;
    }

    /** 角色互斥还限定单个角色的继承组合。 */
    public boolean checksRoleHierarchy() {
      return checksRoleHierarchy;
    }

    /** 共现冲突需要给出缺失的成员。 */
    public boolean showsMissingMembers() {
      return showsMissingMembers;
    }

    /** 独立约束策略决定集合是否满足当前规则。 */
    public boolean violated(int present, int size, Integer limit) {
      return policy.violated(present, size, limit);
    }

    /** 由明确的集合规模和可选上限得出约束结论。 */
    @FunctionalInterface
    private interface Policy {
      boolean violated(int present, int size, Integer limit);
    }
  }

  /** 启停状态变化生成新的聚合状态。 */
  public AuthorizationRule withStatus(ResourceStatus newStatus) {
    return new AuthorizationRule(id, name, type, relation, newStatus, memberIds, limit);
  }
}
