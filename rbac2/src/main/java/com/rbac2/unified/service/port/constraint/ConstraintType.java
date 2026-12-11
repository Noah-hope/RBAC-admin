package com.rbac2.unified.service.port.constraint;

/** 授权约束的关系和规则类型。 */
public final class ConstraintType {
  private ConstraintType() {}

  /** 约束所使用的授权关系。 */
  public enum Relation {
    USER_ROLE, ROLE_PERMISSION
  }

  /** 规则类型及其校验范围。 */
  public enum Type {
    CARDINALITY,
    MUTUAL_EXCLUSION,
    CO_OCCURRENCE;

    /** 此规则统计角色或权限的占用人数，而非同一主体的组内成员。 */
    public boolean countsHolders() {
      return this == CARDINALITY;
    }

    /** 此规则同时校验角色自身与祖先的组合。 */
    public boolean checksInheritance() {
      return this == MUTUAL_EXCLUSION;
    }
  }
}
